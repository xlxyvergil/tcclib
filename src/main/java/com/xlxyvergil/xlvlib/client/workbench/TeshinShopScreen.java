package com.xlxyvergil.xlvlib.client.workbench;

import com.xlxyvergil.xlvlib.recipe.ShopCatalogManager;
import com.xlxyvergil.xlvlib.recipe.ShopDisplayRules;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlotGroup;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlots;
import com.xlxyvergil.xlvlib.workbench.menu.TeshinPages;
import com.xlxyvergil.xlvlib.workbench.menu.TeshinActionContext.*;
import com.xlxyvergil.xlvlib.modding.net.ModdingNet;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModPanelFrame;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModPanelModuleBox;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModPanelModules;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModPanelPages;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModPanelResolution;
import com.xlxyvergil.xlvlib.fusion.EngineSettings;
import com.xlxyvergil.xlvlib.fusion.FusionVesselItem;
import com.xlxyvergil.xlvlib.workbench.net.WorkbenchNet;
import com.xlxyvergil.xlvlib.workbench.net.ShopBuyC2SPacket;
import com.xlxyvergil.xlvlib.workbench.net.ShopSellC2SPacket;
import com.xlxyvergil.xlvlib.workbench.net.ShopUpgradeC2SPacket;
import com.xlxyvergil.xlvlib.workbench.menu.TeshinShopMenu;
import com.xlxyvergil.xlvlib.fusion.FusionData;
import com.xlxyvergil.xlvlib.fusion.FusionUpgradeUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import com.xlxyvergil.xlvlib.client.gui.paint.GuiGradientDirection;
import com.xlxyvergil.xlvlib.client.gui.paint.GuiRect;
import com.xlxyvergil.xlvlib.fx.contract.shard.guipaint.VanillaGuiPaint;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import javax.annotation.Nullable;

/**
 * 泰辛商店界面：340×240，全部用 fill / renderItem / drawString 画出来，不依赖任何贴图。
 * 列表 + 搜索 + 购物车 + 购买按钮。
 *
 * <p>本类只允许在物理客户端加载：由 {@code client.LibWorkbenchClient} 在 {@code FMLClientSetupEvent}
 * 里通过 {@code MenuScreens.register} 引用，服务端类不静态引用本类。</p>
 */
@OnlyIn(Dist.CLIENT)
public class TeshinShopScreen extends AbstractContainerScreen<TeshinShopMenu> {

    /**
     * 固定面板：所有页签共用 341×240（原设计 512×320），不随窗口缩放。341×240 是仅默认改装槽位时的实际最小尺寸：
     * 改装页右侧模块区至少 180×96（默认改装模块），出售/强化/改装页底部不再预留内融核心池条后，
     * 背包区以上刚好完整容纳它。改装页按可用高度把生效模块依次装入同一页，只有当前页放不下时才分页并显示
     * 上一页/下一页按钮；任何单模块都必须完整落在模块视口内，不缩小、不纵向滚动。画布更小时由
     * {@link #renderCanvasTooSmallNotice} 给出不裁切、不断连的明确提示。
     */
    private static final int FIXED_PANEL_W = 341;
    private static final int FIXED_PANEL_H = 240;

    private static final int PAD = 8;
    /** tab 条高度：单行标签模式下的页签高度。 */
    private static final int TAB_H = 18;
    /** 两行标签模式的页签高度：两行 8px 文字 + 上下留白 + 底部下划线。 */
    private static final int TAB_H_TWO_LINE = 22;
    /** 两行标签模式下页签条相对面板顶部的下移量：页签底边仍给内容区留出 2px。 */
    private static final int TAB_TOP_TWO_LINE = 2;
    /** 页签标签左右留白（每侧）与页签之间的间隔。 */
    private static final int TAB_SIDE_PAD = 4;
    private static final int TAB_GAP = 4;
    /** 两行模式里单行宽不超过它的短标签（如「出售」）保持单行，避免拆成两个单字。 */
    private static final int TAB_TWO_LINE_MIN_TEXT_W = 18;
    /** 两行标签：第一行相对页签顶的偏移与行距（第二行 = 偏移 + 行距）。 */
    private static final int TAB_TWO_LINE_TEXT_Y = 2;
    private static final int TAB_TWO_LINE_LINE_STEP = 9;
    /** tab 条相对面板顶部的下移量：让面板的金色顶线/饰角落在 tab 上方，成为干净的 header。 */
    private static final int TAB_TOP = 4;
    /**
     * 面板顶部区块高度：原来的 22 + tab 条。
     * 购买页所有区域的 Y 都从 {@link #listY}（= HEADER_H + 4）派生，改这一个常量即可整体下移，
     * 不要逐处手改，否则滚动条 / 命中区 / 步进器会各自偏移。
     */
    private static final int HEADER_H = 22 + TAB_H + TAB_TOP;
    /**
     * 内容区顶边（面板相对）：页签条下方固定位置，单行/两行标签都不变，
     * 购买页、出售页、强化页与改装模块视口的高度因此不受标签换行影响。
     */
    private static final int CONTENT_TOP = TAB_TOP + TAB_H + 4;
    // 顶部只放搜索框与购买按钮，货币信息挪到面板左下角
    private static final int BASE_ROW_H = 24;
    private static final int MIN_ROW_H = 20;
    private static final int BASE_CART_ROW_H = 20;
    // 购物车一行至少要放得下 16px 物品图标 + 上下留白，否则图标和文字会挤在一起
    private static final int MIN_CART_ROW_H = 18;
    private static final int CART_TITLE_H = 14;
    /** 表头（名称 / 单价 / 数量 / 总计）占的高度；比字体高 5px，让表头文字和下面的行之间留出空隙。 */
    private static final int CART_HEADER_H = 13;
    /** 商品列表表头（名称 / 单价 / 数量 / 总计）占的高度，和购物车表头等高。 */
    private static final int LIST_HEADER_H = CART_HEADER_H;
    /** 面板底部条：左下角放货币图标与持有量，右下角放「需要支付」。 */
    private static final int CART_FOOTER_H = 18;
    private static final int GAP = 6;
    /**
     * 改装页整体右移量（px）：普通槽群、武器格、背包与快捷栏一起右移，给左侧属性栏让出宽度。
     * 下游注册的扩展槽组位置相对普通网格原点计算，
     * 因此会自动随普通网格原点一起右移；右移后若超出面板，会按已注册槽组的最右边界自动夹紧。
     */
    private static final int MOD_LAYOUT_SHIFT_X = 64;
    // 行内四段：图标+名称列、单价列、−/数量/＋ 控件、价格区。剩余宽度都归价格区，价格在区内居中。
    private static final int NAME_COL_W = 130;
    // 行左侧图标占的宽度（16px 物品图标 + 与名称之间的 6px 空隙）
    private static final int NAME_LEAD_W = 20;
    // 单价列（窄列，只放 1~3 位数字）
    private static final int UNIT_COL_W = 28;
    private static final int UNIT_GAP = 6;
    // 列中心按行宽百分比定位：单价 42%、数量 63%，窗口缩放时四列位置等比移动
    private static final int UNIT_CENTER_PCT = 42;
    private static final int QTY_CENTER_PCT = 63;
    // 「− 数量 ＋」控件块：12px 按钮 + 2 间距 + 数量格 + 2 间距 + 12px 按钮
    private static final int STEP_BTN_W = 12;
    private static final int QTY_W = 34;
    private static final int STEP_W = STEP_BTN_W + 2 + QTY_W + 2 + STEP_BTN_W;
    private static final int PRICE_GAP = 6;
    // 价格区最小宽度：999 × 64 = 63936 这类 5 位数也能完整居中
    private static final int PRICE_MIN_W = 34;
    // 行内容与行左右边的最小留白，窗口再小价格也不会贴边
    private static final int ROW_SIDE_PAD = 8;
    private static final int MIN_BODY_H = 96;

    // 奥罗金（Orokin）主题「浅色圣所」：象牙白/珍珠浅色面板底 + 暖金描边/页签/按钮 +
    // 深青蓝文字/次级 + 金色强调。浅底深字保证对比；金色强调在浅底上取深金，避免过曝。
    /** 通用描边（外框 / 禁用按钮 / 未聚焦输入框）：柔和暖金，浅底上低调不抢戏。 */
    private static final int COLOR_FRAME = 0xFFB99B5E;
    /** 面板渐变：象牙白 → 珍珠浅底。 */
    private static final int COLOR_PANEL_TOP = 0xF5F8F2E2;
    private static final int COLOR_PANEL_BOTTOM = 0xF5EFE6CF;
    /** 面板主外框 / 顶线用暖金。 */
    private static final int COLOR_PANEL_FRAME = 0xFFC9A24B;
    /** 模块盒子外框：与面板金边同色，画在各模块实际占地区域外侧 1px。 */
    private static final int COLOR_MODULE_FRAME = 0xFFC9A24B;
    private static final int COLOR_ROW = 0xFFF4EDDA;
    private static final int COLOR_ROW_HOVER = 0xFFEAE0C4;
    private static final int COLOR_ROW_SELECTED = 0xFFDCE8F2;
    private static final int COLOR_ROW_LINE = 0xFFD9CDB2;
    /** 主文字深青蓝、次要文字青灰，浅底深字保证可读。 */
    private static final int COLOR_TEXT = 0xFF1E3A4C;
    private static final int COLOR_TEXT_DIM = 0xFF5C7080;
    /** 价格 / 强调数值用深金（浅底上亮金会糊，压深一档）。 */
    private static final int COLOR_PRICE = 0xFF9C7210;
    private static final int COLOR_BAD = 0xFFB3261E;
    private static final int COLOR_STAT_GOOD = 0xFF2E7D32;
    private static final int COLOR_BUTTON = 0xFFF0E2C0;
    private static final int COLOR_BUTTON_HOVER = 0xFFE6D2A2;
    private static final int COLOR_QTY_BG = 0xFFFBF7EC;
    /** 背包槽：暖金边框 + 珍珠浅底。 */
    private static final int COLOR_SLOT_BORDER = 0xFFB08D45;
    private static final int COLOR_SLOT_PLAYER_BG = 0xFFF1E9D6;
    /** 特殊槽：紫水晶边框 + 淡紫底；赋能槽：能量蓝边框 + 淡蓝底，与普通暖金槽区分。 */
    private static final int COLOR_SPECIAL_SLOT_BORDER = 0xFF7B5EA7;
    private static final int COLOR_SPECIAL_SLOT_BG = 0xFFF1ECF8;
    private static final int COLOR_ARCANE_SLOT_BORDER = 0xFF1F7A9C;
    private static final int COLOR_ARCANE_SLOT_BG = 0xFFE8F4F8;
    private static final int COLOR_SCROLL_TRACK = 0xFFE5DCC4;
    private static final int COLOR_SCROLL_THUMB = 0xFFC9A24B;
    /** 金色强调：选中页签下划线、按钮描边、面板饰角、分隔线（浅底取深金保证可见）。 */
    private static final int COLOR_ACCENT_GOLD = 0xFFB8860B;
    private static final int COLOR_ACCENT_GOLD_BRIGHT = 0xFFD4AF37;
    /** 能量蓝：选中态 / 悬停辉光的冷色点缀，浅底上取深蓝一档。 */
    private static final int COLOR_ENERGY_BLUE = 0xFF2E7FA8;

    /** 拖拽滚动条的状态：商品列表 / 购物车 / 待售区 / 属性栏（模块区不再滚动，由页箭头分页）。 */
    private static final int DRAG_NONE = 0;
    private static final int DRAG_LIST = 1;
    private static final int DRAG_CART = 2;
    private static final int DRAG_SELL = 3;
    private static final int DRAG_MOD_STATS = 4;
    /** 滚动条的可点宽度：画出来 4px，实际给光标留 12px 的容错。 */
    private static final int SCROLL_HIT_W = 12;

    // ── 出售页 ──
    /** 标题行（「待售」+ 合计 + 出售按钮）的高度，按钮本身就是 16px。 */
    private static final int SELL_TITLE_H = 16;
    private static final int SELL_TITLE_GAP = 2;
    private static final int SELL_BTN_W = 56;
    private static final int SELL_BTN_H = 16;
    /** 背包网格：9 列 × 18px，3 行主背包 + 4px 间隔 + 1 行快捷栏。 */
    private static final int INV_COLS = 9;
    private static final int INV_CELL = 18;
    private static final int INV_GRID_W = INV_COLS * INV_CELL;
    private static final int INV_BLOCK_H = 4 * INV_CELL + 4;

    // ── tab 条与强化页 ──

    /**
     * 标签栏的显示顺序：由 {@code TeshinPages.displayTabs()} 统一给出
     * （购买 → 扩展商店 → 出售 → 强化 → 改装 → 扩展页）。
     *
     * <p>下标 0..n 只是显示位次；页签身份（button 号）由 {@code tabAt} 取回，切换与命中都按它走。</p>
     */
    private final java.util.List<com.xlxyvergil.xlvlib.workbench.menu.TeshinPages.Tab> displayTabs =
            com.xlxyvergil.xlvlib.workbench.menu.TeshinPages.displayTabs();
    private final int tabCount = displayTabs.size();
    private String tabKey(int i) {
        return displayTabs.get(i).translationKey();
    }
    private int tabAt(int i) {
        return displayTabs.get(i).button();
    }
    /** 改装页右上角「< / >」模块翻页按钮：18×17，与主标签同一行，右对齐并预留独立区域。 */
    private static final int MOD_PAGE_BTN_W = 18;
    private static final int MOD_PAGE_BTN_H = TAB_H - 1;
    private static final int MOD_PAGE_BTN_GAP = 6;

    /** 升级栏位边长：真实 Slot 的 16×16 内容区（外框由槽位那套 18×18 边框画）。 */
    private static final int UPGRADE_CELL = 16;
    /** 强化页控件行高度：12px 的 ± 与 14px 的输入框都放得下。 */
    private static final int UPGRADE_ROW_H = 16;
    /** 目标等级输入框宽度：两位数字 + 光标，不需要更宽。 */
    private static final int UPGRADE_LEVEL_W = 28;
    /** 输入框高度：比控件行矮 2px，上下各留 1px，和 ± 按钮视觉上居中对齐。 */
    private static final int UPGRADE_INPUT_H = 14;
    /** 升级 / 取出按钮尺寸：与出售按钮同一套。 */
    private static final int UPGRADE_BTN_W = 56;
    private static final int UPGRADE_BTN_H = 16;
    /** 强化页「内融核心：N」与升级按钮底边的间距（px）。 */
    private static final int UPGRADE_POOL_GAP = 6;

    /** 强化页的两种栏位状态：空 / 可升级改装件。 */
    private static final int UPGRADE_MODE_NONE = 0;
    private static final int UPGRADE_MODE_ITEM = 1;

    private final Map<Integer, Integer> cart = new LinkedHashMap<>();

    /**
     * 本帧的商品表快照：来自数据包（{@link ShopCatalogManager}），在 {@code refreshFilter()} 时重建一次。
     * 购物车存的是这张表的下标，购买时再按下标换成商品配方 id 发给服务端。
     */
    private List<ShopCatalogManager.Entry> catalog = List.of();    /** 每行记住的数量（与是否勾选无关），只有重新打开界面时才回到 1。 */
    private final Map<Integer, Integer> quantities = new LinkedHashMap<>();
    private final List<Integer> filtered = new ArrayList<>();
    private int scroll;
    private int cartScroll;
    /** 正在拖拽哪一根滚动条（0 没有 / 1 商品列表 / 2 购物车）。 */
    private int draggingScrollbar = DRAG_NONE;
    /** 按下时光标相对拇指顶部的偏移，拖动时保持这个偏移，拇指不会跳。 */
    private double dragGrabOffset;
    /** 按下时记住的那根滚动条的几何：拖动中只按这些值换算，不再回头查当前页。 */
    private int dragTrackY;
    private int dragTrackH;
    private int dragTotal;
    private int dragVisible;
    private int hoveredRow = -1;
    private String queryText = "";
    private String loadedQuery = "";
    private EditBox search;
    private EditBox qtyEdit;
    private Button buyButton;
    /** 正在手动输入数量的行号（-1 表示没有在输入）。 */
    private int editingRow = -1;

    /** 当前页：{@link TeshinShopMenu#TAB_BUY} 购买 / {@link TeshinShopMenu#TAB_SELL} 出售。 */
    private int tab = TeshinShopMenu.TAB_BUY;
    /** 待售区滚动位置（以「第几行」计）。 */
    private int sellScroll;
    private int hoveredSellRow = -1;
    /**
     * 服务端出售区列表的本地只读副本；所有权在服务端，这里只用来画。
     *
     * <p>由 {@code ShopSaleListS2CPacket} 整份替换（{@link #onSaleList(List)}）。出售区没有
     * 定长容器了，所以客户端再也读不到原版槽位，这份副本是唯一的渲染数据源。</p>
     */
    private final List<ItemStack> saleItems = new ArrayList<>();
    /**
     * 待售区的行下标（= {@link #saleItems} 的位置，按顺序）。
     * 列表没有空洞，所以它只是 0..size-1；保留这一层是为了「行号 → 列表下标」的映射，
     * {@code ACTION_REMOVE} 传的就是行对应的列表下标。
     */
    private final List<Integer> sellLines = new ArrayList<>();

    // 每帧/每次 init 计算出的布局（GUI 空间坐标）
    private int panelW = FIXED_PANEL_W;
    private int panelH = FIXED_PANEL_H;
    private int listX;
    private int listY;
    private int listW;
    private int listH;
    private int rowW;
    private int visibleRows = 5;
    private int cartX;
    private int cartY;
    private int cartW;
    private int cartH;
    private int cartVisible = 3;
    private int rowH = BASE_ROW_H;
    private int cartRowH = BASE_CART_ROW_H;
    // ── 标签栏（面板相对坐标） ──
    /** 当前页签条的下移量与高度：标签需要两行时变高，但不越过 {@link #CONTENT_TOP}。 */
    private int tabTop = TAB_TOP;
    private int tabH = TAB_H;
    /** 每个显示位次页签的左边界与宽度（按文字自适应，宽度不必相等）。 */
    private final int[] tabX = new int[tabCount];
    private final int[] tabW = new int[tabCount];
    /** 每个页签已换行的标签文字（1 行或 2 行）。 */
    private final String[][] tabLines = new String[tabCount][];
    // 出售页（全部是面板相对坐标，与菜单 Slot.x/y 同一套）
    private int sellVisible = 3;
    private int sellRowH = MIN_CART_ROW_H;
    /** 待售表头 + 行区实际占的高度。 */
    private int sellH;
    private int invGridX;
    private int invGridY;
    private int hotbarX;
    private int hotbarY;

    // ── 强化页 ──
    /** 升级栏位的左上角（面板相对坐标，直接传给 {@code applyTabLayout}，与 Slot.x/y 同一套）。 */
    private int upgradeX;
    private int upgradeY;
    /** 「升级 / 取出」按钮的顶部：在说明行下面，与栏位同一条竖直中轴。 */
    private int upgradeBtnY;
    /** 控件行（− / 数字 / ＋ 或 输入框 + 按钮）的顶部。 */
    private int upgradeRowY;
    /** 说明行的顶部（当前等级 / 上限 / 消耗 或 池 / 剩余容量）。 */
    private int upgradeInfoY;
    /** 目标等级（改装件模式）；栏位内容变化时重置为当前等级。 */
    private int upgradeTarget;
    /**
     * 上一次在栏位里看到的物品快照，只用来判断「栏位内容变了」。
     *
     * <p>整份比对（含 NBT）而不是只比物品：升级成功后物品还是那件物品、只有等级 NBT 变了，
     * 也必须识别成「内容变了」，否则目标等级会停在旧值上。</p>
     */
    private ItemStack upgradeSeen = ItemStack.EMPTY;
    /** 强化页的目标等级输入框：只收两位数字。 */
    private EditBox upgradeLevelEdit;

    // ── 改装页 ──
    /** 改装页面板相对坐标：武器格与 2×4 改装位网格左上角（由 layoutModPage 计算）。 */
    private int modWeaponX;
    private int modWeaponY;
    private int modGridX;
    private int modGridY;
    /** 左侧「武器属性加成」名单区（面板相对坐标）：属性列在左、mod 槽在右。 */
    private int modStatsX;
    private int modStatsY;
    private int modStatsW;
    private int modStatsH;
    /** 当前布局是否按「武器格有武器」摆出了 10 个改装位；同步到的武器变化后下一帧重排。 */
    private boolean modLayoutHasWeapon = true;
    /** 全部生效模块各自独占一页的分页结果（由 layoutModPage 计算）。 */
    private WeaponModPanelPages modPanelPages;
    /** 当前模块页下标（0 起，按模块 order 升序；切主标签/重开回 0，缩放/模块变化时夹紧）。 */
    private int modModulePage;
    /** 当前页模块的解析结果（只激活本页模块的盒子与槽位）。 */
    private WeaponModPanelResolution modPanelResolution;
    /** 上一页 / 下一页箭头按钮的悬停缓动值（0..1）。 */
    private float modPagePrevHoverAnim;
    private float modPageNextHoverAnim;
    /** 上一次布局时的 GUI 画布尺寸：窗口/界面缩放变化后属性栏滚动归零（模块页码保留并夹紧）。 */
    private int modLayoutLastWidth = -1;
    private int modLayoutLastHeight = -1;
    /** 改装页左侧属性列表的滚动偏移（单位：行）；属性全部画完，显示不下时由滚轮上下滑动。 */
    private int modStatsScroll;
    /** 属性正文与数值统一使用 100% 原版字号（不缩放）；标题单独用 {@link #MOD_STATS_TITLE_SCALE}。 */
    private static final float MOD_STATS_TEXT_SCALE = 1.0F;
    /** 标题「武器属性加成」在 100% 基础上放大 15%。 */
    private static final float MOD_STATS_TITLE_SCALE = 1.15F;
    /** 正文相邻两行的推进量（px）：文字 8px 高，下方 11px 处画行下划线，再留出到下一行的间距。 */
    private static final int MOD_STATS_ROW_ADVANCE = 16;
    /** 每行自己的下划线相对该行文字顶部的偏移：文字与下划线间 3px，下划线与下一行间 3px。 */
    private static final int MOD_STATS_UNDERLINE_OFFSET = 11;
    /** 行下划线的粗细（px）。 */
    private static final int MOD_STATS_UNDERLINE_THICKNESS = 2;
    /** 100% 字号下的实际屏幕行距（px，等于行推进量，保证末行下划线仍在视口内）。 */
    private static final int MOD_STATS_LINE_H = 16;
    /** 放大后的标题占 11px + 分隔线 1px + 间距 4px，之后才是属性正文视口。 */
    private static final int MOD_STATS_ROWS_TOP = 16;

    // 绘制层级：z 越大越靠前。
    //
    // 关键约束：**内容层必须低于 232**。原版把「鼠标携带物品」（左键拾起后跟着光标走的那一叠）
    // 画在相对 z=232 的位置，内容层高过它就会把光标上的物品整块盖住——玩家左键点了背包里的东西，
    // 却看不到手上拿着什么，移出面板范围才又出现。
    // 于是：面板 100 < 重绘槽位/控件 200 < 原版携带物品 232 < 原版 tooltip 400 < 本类 tooltip 500。
    private static final double CONTENT_Z = 100.0D;
    private static final double WIDGET_Z = 200.0D;
    private static final double TOOLTIP_Z = 500.0D;

    // ── 自研绘制层：原版 GuiGraphics.fill/fillGradient + 自有缓动/颜色数学 ──
    // 原先的纯色底 + 1px 外描边、实心/渐变矩形、扫光与辉光全部改由 VanillaGuiPaint 直接写入
    // 原版 GUI 缓冲，随屏幕自身 pose 的 z 分层提交；无第三方纹理、着色器或延迟队列。
    private final VanillaGuiPaint paint = new VanillaGuiPaint();

    /** 各页签 / 主按钮的悬停缓动值（0..1），每帧向目标逼近再用缓动曲线塑形，得到柔和辉光过渡。 */
    private final float[] tabHoverAnim = new float[tabCount];
    private float sellBtnHoverAnim;
    private float upgradeBtnHoverAnim;
    /** 本帧光标位置（render 开头记录），供自绘按钮 / 槽位算悬停辉光，不改任何命中逻辑。 */
    private int frameMouseX;
    private int frameMouseY;

    public TeshinShopScreen(TeshinShopMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    // ── 视觉小工具（只服务绘制层，不碰任何逻辑 / 命中区） ──

    /** 给 RGB 颜色套一个 alpha（0..255）。 */
    private static int withAlpha(int color, int alpha) {
        return (Mth.clamp(alpha, 0, 255) << 24) | (color & 0xFFFFFF);
    }

    /** QUAD_IN_OUT 同值缓动（与 VanillaGuiPaint 的浮点运算口径一致），把线性逼近值变成柔和缓入缓出。 */
    private static float ease01(float t) {
        return VanillaGuiPaint.easeQuadInOut(Mth.clamp(t, 0f, 1f));
    }

    /** 每帧把当前值向目标逼近一小步（约 7 帧到满），配合 {@link #ease01} 得到平滑过渡。 */
    private static float approach(float cur, float target) {
        float d = target - cur;
        float step = 0.15f;
        return Math.abs(d) <= step ? target : cur + Math.signum(d) * step;
    }

    /** 在矩形外画一圈柔和辉光（半透明环），strength 由缓动值控制；元素本体随后盖住中心只留光环。 */
    private void drawGlow(GuiGraphics g, int x, int y, int w, int h, int color, float strength) {
        if (strength <= 0.02f) {
            return;
        }
        int a = (int) (ease01(strength) * 80);
        this.paint.bind(g).outerGlow(new GuiRect(x, y, w, h),
                withAlpha(color, a / 2), withAlpha(color, a));
    }

    /** 沿一条 1px 横线画一段来回扫动的高光（面板头部 / 选中页签下划线的「扫光」）。 */
    private void drawSweepGlint(GuiGraphics g, int x, int y, int w, int color, long periodMs, int segW) {
        if (w <= 4) {
            return;
        }
        float phase = (System.currentTimeMillis() % periodMs) / (float) periodMs;
        // 三角波来回扫，避免单向扫到尽头突然跳回
        float tri = phase < 0.5f ? phase * 2f : (1f - phase) * 2f;
        int seg = Math.min(segW, w);
        int sx = x + (int) ((w - seg) * ease01(tri));
        int half = Math.max(1, seg / 2);
        // 水平渐变（左→右为首色到末色）：前半 0→满 alpha，后半 满 alpha→0。
        this.paint.bind(g);
        this.paint.fillGradient(new GuiRect(sx, y, half, 1), withAlpha(color, 0), color,
                GuiGradientDirection.LEFT_TO_RIGHT);
        this.paint.fillGradient(new GuiRect(sx + half, y, seg - half, 1), color, withAlpha(color, 0),
                GuiGradientDirection.LEFT_TO_RIGHT);
    }

    /**
     * 主题化自绘按钮（出售 / 升级 / 取出共用）：自绘底色 + 金描边，悬停时内填充 eased 提亮 +
     * 外缘暖金辉光，顶缘一条高光。禁用态灰边灰字。只改绘制，命中区仍由各自原有 inside 判定。
     */
    private void drawActionButton(GuiGraphics g, int x, int y, int w, int h, boolean enabled,
                                  float hoverAnim, Component label) {
        if (enabled) {
            this.drawGlow(g, x, y, w, h, COLOR_ACCENT_GOLD, hoverAnim);
        }
        this.paint.bind(g);
        if (enabled) {
            this.paint.rectAndBorder(new GuiRect(x, y, w, h), COLOR_BUTTON, COLOR_ACCENT_GOLD);
        } else {
            this.paint.rectAndBorder(new GuiRect(x, y, w, h), 0xFFE7E1D0, COLOR_FRAME);
        }
        float e = ease01(hoverAnim);
        if (enabled && e > 0.02f) {
            this.paint.fillRect(new GuiRect(x + 1, y + 1, w - 2, h - 2),
                    withAlpha(COLOR_BUTTON_HOVER, (int) (e * 255)));
        }
        if (enabled) {
            g.fill(x + 1, y + 1, x + w - 1, y + 2,
                    e > 0.5f ? COLOR_ACCENT_GOLD_BRIGHT : COLOR_ACCENT_GOLD);
        }
        this.drawCentered(g, label, x + w / 2, y + (h - 8) / 2, enabled ? COLOR_TEXT : COLOR_TEXT_DIM, true);
    }

    @Override
    protected void init() {
        // 数据包商品表先建好，layout() 要按它的条数算行数上限
        this.catalog = this.currentCatalog();
        this.layout();
        super.init();
        this.createWidgets();
        this.refreshFilter();
        // 初次进入出售页在选页 ACK 后同步，窗口缩放重建时也只允许在出售页请求。
        if (tab == TeshinShopMenu.TAB_SELL) WorkbenchNet.sendShopSell(ShopSellC2SPacket.ACTION_SYNC, 0);
    }

    private void createWidgets() {
        // 顶部一行：货币图标 + 搜索框 + 购买按钮，宽度不够时按钮和搜索框一起收
        int searchX = this.leftPos + PAD;
        int buyW = Mth.clamp(this.panelW / 4, 60, 96);
        int buyX = this.leftPos + this.panelW - PAD - buyW;
        int searchW = Math.max(60, buyX - 6 - searchX);
        // 顶部一行的内容在 tab 条下面（不再是面板最顶上 4px 处）
        int headerY = this.topPos + CONTENT_TOP;
        this.search = new LayeredEditBox(this.font, searchX, headerY, searchW, 16,
                Component.translatable("xlvlib.shop.search"), WIDGET_Z);
        this.search.setMaxLength(32);
        this.search.setHint(Component.translatable("xlvlib.shop.search_hint"));
        this.search.setValue(this.queryText);
        this.addRenderableWidget(this.search);

        this.buyButton = new LayeredButton(buyX, headerY, buyW, 16,
                Component.translatable("xlvlib.shop.buy_selected"), button -> this.sendPurchase(), WIDGET_Z);
        this.addRenderableWidget(this.buyButton);

        // 数量输入框：平时藏着，点某行的数量格子时才盖到那一格上。
        // 上限与协议一致（9999），正常交易到不了这个数。
        this.editingRow = -1;
        this.qtyEdit = new LayeredEditBox(this.font, this.leftPos, this.topPos, QTY_W, 12,
                Component.empty(), WIDGET_Z);
        int maxDigits = Integer.toString(ShopBuyC2SPacket.MAX_COUNT_PER_LINE).length();
        this.qtyEdit.setMaxLength(maxDigits);
        this.qtyEdit.setFilter(text -> text.matches("\\d{0," + maxDigits + "}"));
        this.qtyEdit.setVisible(false);
        this.addRenderableWidget(this.qtyEdit);

        // 打开界面时可能已经不是购买页（重开的窗口、缩放后重建控件）：按当前 tab 定初始可见性
        this.search.setVisible(this.isBuyTab());
        this.buyButton.visible = this.isBuyTab();

        // 强化页的目标等级输入框：坐标在 positionUpgradeWidgets 里按 layout() 算出的面板相对值定位。
        // 上限 2 位够 0..99 级用，真正的夹紧在提交时与服务端各做一次。
        this.upgradeLevelEdit = new LayeredEditBox(this.font, 0, 0, UPGRADE_LEVEL_W, UPGRADE_INPUT_H,
                Component.empty(), WIDGET_Z);
        this.upgradeLevelEdit.setMaxLength(2);
        this.upgradeLevelEdit.setFilter(text -> text.matches("\\d{0,2}"));
        this.upgradeLevelEdit.setVisible(false);
        this.addRenderableWidget(this.upgradeLevelEdit);

        this.positionUpgradeWidgets();
        // 窗口缩放会重建控件，而 upgradeSeen 记的是「上一次的栏位内容」、不会跟着变：
        // 只靠 syncUpgradeState 的「内容变了」分支的话，新输入框会一直是空的。
        // 所以这里无条件按当前目标等级回填一次，再让 syncUpgradeState 处理「内容其实变了」的情况。
        // 输入框呈现显示等级（内部值 + 显示偏移）；upgradeTarget 本身始终是内部 0-based
        this.upgradeLevelEdit.setValue(Integer.toString(this.upgradeTarget + displayRankOffset()));
        // 打开界面时栏位里可能已经有东西（服务端在菜单构造后同步过来），先按内容摆一次
        this.syncUpgradeState();
    }

    /**
     * 固定大面板：所有页签共用 {@link #FIXED_PANEL_W}×{@link #FIXED_PANEL_H}，不随窗口/缩放改变内部几何。
     * 画布放不下固定尺寸时 {@link #renderCanvasTooSmallNotice} 给出明确提示，不裁切、不改变固定尺寸。
     * 行高随可用高度拉伸但不超过基准行高，多出来的像素给购物车。
     */
    private void layout() {
        // 缩放/窗口尺寸变化会重建界面：属性栏独立滚动归零；模块页码保留，随后由 layoutModPage 夹进新的合法范围。
        if (this.modLayoutLastWidth != -1 && (this.modLayoutLastWidth != this.width || this.modLayoutLastHeight != this.height)) {
            this.modStatsScroll = 0;
        }
        this.modLayoutLastWidth = this.width;
        this.modLayoutLastHeight = this.height;
        this.panelW = FIXED_PANEL_W;
        this.panelH = FIXED_PANEL_H;
        int panelH = FIXED_PANEL_H;

        this.listX = PAD;
        this.rowW = this.panelW - PAD * 2;
        this.listW = this.rowW;
        this.listY = HEADER_H + 4;

        // 列表 + 购物车一共能用的高度（底部还要给货币 / 需要支付那条留位置）
        int bodyH = Math.max(MIN_BODY_H, panelH - this.listY - GAP - CART_FOOTER_H - PAD);

        int maxRows = Math.max(1, this.catalog.size());
        // 购物车至少保证能看见两条明细，否则表头加一行字就没什么可看的了
        int cartMin = CART_TITLE_H + CART_HEADER_H + 2 * MIN_CART_ROW_H;
        // 列表与购物车<b>对半分</b>可用高度：原来购物车封顶 6 行、只占三分之一，
        // 结果列表挤、购物车底部留一大块空白。现在两边各占一半，各自按最小行高尽量多放。
        int listMin = LIST_HEADER_H + MIN_ROW_H;
        int cartBlockH = Mth.clamp(bodyH / 2, cartMin, Math.max(cartMin, bodyH - listMin));
        int listSpace = Math.max(listMin, bodyH - cartBlockH);
        // 表头先从列表区里切走一块，剩下的才是行区
        int rowsSpace = Math.max(MIN_ROW_H, listSpace - LIST_HEADER_H);
        int listRows = Mth.clamp(rowsSpace / MIN_ROW_H, 1, maxRows);
        // 行高封顶在基准值：再高就会把名称和控件拉散、一屏也放不下几行
        this.rowH = Mth.clamp(rowsSpace / listRows, MIN_ROW_H, BASE_ROW_H);
        this.visibleRows = listRows;
        this.listH = LIST_HEADER_H + listRows * this.rowH;

        int cartBlock = Math.max(cartMin, bodyH - this.listH);
        this.cartVisible = Mth.clamp((cartBlock - CART_TITLE_H - CART_HEADER_H) / MIN_CART_ROW_H, 1, 16);
        this.cartRowH = Math.max(MIN_CART_ROW_H,
                (cartBlock - CART_TITLE_H - CART_HEADER_H) / this.cartVisible);
        this.cartH = cartBlock;

        this.cartX = PAD;
        this.cartW = this.rowW;
        this.cartY = this.listY + this.listH + GAP;

        // 固定尺寸：四个页签共用同一个 panelW/panelH，切换/缩放时面板不会跳动。
        this.imageWidth = this.panelW;
        this.imageHeight = this.panelH;

        // 窗口缩放变化后可见行数可能变少，滚动位置要跟着收敛，否则会停在空白区
        this.scroll = Mth.clamp(this.scroll, 0, Math.max(0, this.filtered.size() - this.visibleRows));
        this.cartScroll = Mth.clamp(this.cartScroll, 0, Math.max(0, this.cart.size() - this.cartVisible));

        this.layoutTabBar();
        // 背包栏坐标（三页共用，§7.2）：先按底部锚定算出一份，出售页与强化页再各自往上排
        this.layoutInventoryBlock();
        this.layoutSellPage();
        this.layoutUpgradePage();
        this.layoutModPage();
        // 槽位坐标统一在最后下发：升级栏位依赖 layoutUpgradePage() 算出的 upgradeX/upgradeY
        this.applyTabLayout();
    }

    /**
     * 标签栏布局：宽度按标签文字自适应；文字过多、单行放不下时把较宽的标签均衡拆成两行完整显示。
     *
     * <p>先尝试全部单行（文字宽 + 左右留白）。单行总宽超出可用宽度时切到两行模式：页签条加高到
     * {@link #TAB_H_TWO_LINE} 并整体上移，底边仍让内容区顶边停在 {@link #CONTENT_TOP}，所以购买页、
     * 出售页、强化页与改装模块视口的高度都不变。两行仍放不下时等量收窄最宽的标签，渲染时再按宽度
     * 截断保底。右侧为改装页 {@code < / >} 模块翻页按钮预留独立区域，任何语言下都不与箭头重叠。</p>
     */
    private void layoutTabBar() {
        int available = Math.max(12, this.modPagePrevX() - 8 - PAD);
        String[] labels = new String[tabCount];
        int[] singleW = new int[tabCount];
        int totalSingle = Math.max(0, tabCount - 1) * TAB_GAP;
        for (int i = 0; i < tabCount; i++) {
            labels[i] = Component.translatable(tabKey(i)).getString();
            singleW[i] = this.font.width(labels[i]) + TAB_SIDE_PAD * 2;
            totalSingle += singleW[i];
        }
        boolean twoLine = totalSingle > available;
        this.tabTop = twoLine ? TAB_TOP_TWO_LINE : TAB_TOP;
        this.tabH = twoLine ? TAB_H_TWO_LINE : TAB_H;
        int sum = 0;
        for (int i = 0; i < tabCount; i++) {
            if (!twoLine) {
                this.tabLines[i] = new String[] { labels[i] };
                this.tabW[i] = singleW[i];
            } else {
                this.tabLines[i] = this.wrapTabLabel(labels[i]);
                int lineW = 0;
                for (String line : this.tabLines[i]) lineW = Math.max(lineW, this.font.width(line));
                this.tabW[i] = lineW + TAB_SIDE_PAD * 2;
            }
            sum += this.tabW[i];
        }
        int gaps = Math.max(0, tabCount - 1) * TAB_GAP;
        while (tabCount > 0 && sum + gaps > available) {
            int widest = 0;
            for (int i = 1; i < tabCount; i++) {
                if (this.tabW[i] > this.tabW[widest]) widest = i;
            }
            if (this.tabW[widest] <= 12) break;
            this.tabW[widest]--;
            sum--;
        }
        int x = PAD;
        for (int i = 0; i < tabCount; i++) {
            this.tabX[i] = x;
            x += this.tabW[i] + TAB_GAP;
        }
    }

    /**
     * 把一个标签拆成 1~2 行：单行宽不超过 {@link #TAB_TWO_LINE_MIN_TEXT_W} 的短标签保持单行；
     * 其余找使两行中较宽者最小的切点，宽度相同时取更靠后的切点（首行尽量承载完整词组），
     * 带空格的标签自然落在空格处（英文按词换行）。
     */
    private String[] wrapTabLabel(String label) {
        if (label.isEmpty() || this.font.width(label) <= TAB_TWO_LINE_MIN_TEXT_W) {
            return new String[] { label };
        }
        int bestW = Integer.MAX_VALUE;
        int bestCut = -1;
        for (int i = 1; i < label.length(); i++) {
            if (Character.isLowSurrogate(label.charAt(i))) continue;
            String head = label.substring(0, i).stripTrailing();
            String tail = label.substring(i).stripLeading();
            if (head.isEmpty() || tail.isEmpty()) continue;
            int w = Math.max(this.font.width(head), this.font.width(tail));
            if (w <= bestW) {
                bestW = w;
                bestCut = i;
            }
        }
        if (bestCut < 0) return new String[] { label };
        return new String[] {
                label.substring(0, bestCut).stripTrailing(),
                label.substring(bestCut).stripLeading()
        };
    }

    /**
     * 背包栏坐标：三个页签<b>共用这一份</b>算法，任何一页都不许再写第二份。
     *
     * <p>背包区高度固定（3 行主背包 + 4px 间隔 + 1 行快捷栏），<b>从底部往上排</b>、锚定在
     * 面板底部内边距之上（出售/强化/改装页已无内融核心池条，底边只留 {@link #PAD}）。
     * 反过来（从上往下推）在缩放时会把主背包推出面板：待售区高度会随面板高度变化，
     * 而背包区是固定 76px，必须由底部兜住。</p>
     */
    private void layoutInventoryBlock() {
        int blockBottom = this.panelH - PAD;
        this.hotbarY = blockBottom - INV_CELL;
        this.invGridY = this.hotbarY - 4 - 3 * INV_CELL;
        this.invGridX = (this.panelW - INV_GRID_W) / 2;
        this.hotbarX = this.invGridX;
    }

    /**
     * 改装页背包/快捷栏的 X：在全局居中位置基础上右移 {@link #MOD_LAYOUT_SHIFT_X}，
     * 与右侧普通槽群保持原有相对间距，同时让左侧属性栏能用到更宽的整列空间。
     */
    private int modInventoryX() {
        int shifted = this.invGridX + MOD_LAYOUT_SHIFT_X;
        int maxRightAligned = this.panelW - PAD - INV_GRID_W;
        return Math.max(this.invGridX <= maxRightAligned ? this.invGridX : maxRightAligned,
                Math.min(shifted, maxRightAligned));
    }

    /** 把当前页的槽位坐标下发到菜单（四个页签只有这一处调用点）。 */
    private void applyTabLayout() {
        boolean modShowSlots = panelTab() && !this.menu.panelStack().isEmpty();
        this.modLayoutHasWeapon = modShowSlots;
        TeshinShopMenu.ModLayout modLayout = panelTab()
                ? new TeshinShopMenu.ModLayout(this.modWeaponX, this.modWeaponY, this.modGridX, this.modGridY, modShowSlots)
                : TeshinShopMenu.ModLayout.HIDDEN;
        // 模块布局生效时，改装位坐标用解析结果里的 ordinal 坐标阵列；武器格仍走 ModLayout.weaponX/Y
        int[] customSlotX = null;
        int[] customSlotY = null;
        if (panelTab() && this.modPanelResolution != null
                && this.modPanelResolution.isCustomLayoutActive()) {
            // 模块区可纵向滚动：只有完整落在视口内的改装位才摆到真实 Slot 坐标上并接收原版点击/悬停；
            // 被滚动裁掉一部分或完全滚出视口的槽位移到屏外（模块仍按滚动后坐标自绘可见部分）。
            int[] resolvedX = this.modPanelResolution.slotX();
            int[] resolvedY = this.modPanelResolution.slotY();
            customSlotX = new int[resolvedX.length];
            customSlotY = new int[resolvedY.length];
            for (int i = 0; i < resolvedX.length; i++) {
                // 分页解析里非当前页模块的槽位已是 HIDDEN_COORD；再叠加视口完整可见校验，
                // 只有当前页、完整可见的真实 Slot 才落到屏幕坐标，其余全部移出屏幕且不接收点击。
                if (resolvedX[i] != WeaponModPanelResolution.HIDDEN_COORD
                        && resolvedY[i] != WeaponModPanelResolution.HIDDEN_COORD
                        && this.modPanelResolution.isSlotInViewport(i)) {
                    customSlotX[i] = resolvedX[i];
                    customSlotY[i] = resolvedY[i];
                } else {
                    customSlotX[i] = WeaponModPanelResolution.HIDDEN_COORD;
                    customSlotY[i] = WeaponModPanelResolution.HIDDEN_COORD;
                }
            }
        }
        // 改装页的背包格与快捷栏随模块一起右移；出售/强化页仍用居中的原坐标
        int playerGridX = panelTab() ? this.modInventoryX() : this.invGridX;
        int playerHotbarX = panelTab() ? playerGridX : this.hotbarX;
        this.menu.applyTabLayout(this.tab, playerGridX, this.invGridY, playerHotbarX, this.hotbarY,
                this.upgradeX, this.upgradeY, modLayout, customSlotX, customSlotY);
    }

    /**
     * 出售页布局：上半部待售列表、下半部真实背包槽（不再显示底部内融核心池条）。
     * 背包区高度固定（3 行主背包 + 4px 间隔 + 1 行快捷栏），剩下的高度全给待售列表，
     * 行高在 18..20 之间浮动、可见行数在 2..5 之间取，窗口再小也不会把两行挤成一团。
     */
    private void layoutSellPage() {
        int rowsTop = this.sellRowsTop();

        // 背包区坐标由 layoutInventoryBlock() 统一算好（从底部往上排，锚定在面板底部内边距之上），
        // 这里只负责把「背包顶到待售区底」这段剩余高度全给待售列表：行数按可用高度铺满
        // （原来上限 5 行，面板拉高后面板中间会空出一大片），行高在 18..20 之间取
        int sellBlockH = Math.max(CART_HEADER_H + MIN_CART_ROW_H, this.invGridY - GAP - rowsTop);
        int rowsSpace = Math.max(MIN_CART_ROW_H, sellBlockH - CART_HEADER_H);
        this.sellVisible = Math.max(1, Math.min(20, rowsSpace / INV_CELL));
        this.sellRowH = Mth.clamp(rowsSpace / this.sellVisible, MIN_CART_ROW_H, 20);
        this.sellH = CART_HEADER_H + this.sellVisible * this.sellRowH;

        this.sellScroll = Mth.clamp(this.sellScroll, 0, Math.max(0, this.sellLines.size() - this.sellVisible));
    }

    /**
     * 强化页布局（§7.2）：标题 → 16×16 升级栏位（水平居中）→ 控件行 → 说明行。
     *
     * <p>只算<b>面板相对</b>坐标，不碰 {@code leftPos/topPos}：本方法在 {@code init()} 里比
     * {@code super.init()} 更早执行，那时面板还没有居中，只有相对坐标是可用的。
     * 控件（输入框）的绝对坐标在 {@link #positionUpgradeWidgets()} 里另算一次。</p>
     */
    private void layoutUpgradePage() {
        this.upgradeX = (this.panelW - UPGRADE_CELL) / 2;
        // tab 条上方不需要再加一行「强化」标题：页签本身就是标题，重复一遍白占一行高度。
        // 从上到下流式排布：栏位 → 控件行 → 说明两行 → 按钮，全部居中在栏位的竖直中轴上。
        // 正常面板高度足够（内容约 87px）；窗口极小背包上顶时按比例压缩间距，避免压到背包格。
        int top = CONTENT_TOP;
        int avail = this.invGridY - GAP - top;
        float k = Mth.clamp(avail / 87f, 0.5f, 1f);
        int g = Math.max(2, Math.round(GAP * k));
        int g4 = Math.max(2, Math.round(4 * k));
        this.upgradeY = top + g;
        this.upgradeRowY = this.upgradeY + UPGRADE_CELL + g;
        this.upgradeInfoY = this.upgradeRowY + UPGRADE_ROW_H + g4;
        // 说明是两行，第二行占 8px；按钮要退到第二行底边再加一个留白，否则会压在文字上
        this.upgradeBtnY = this.upgradeInfoY + 11 + 8 + g4;
    }

    /**
     * 改装页布局：左侧属性加成列 + 2×4 普通网格 + 网格右侧的特殊槽（下）/赋能槽（上），
     * 武器格在两行普通槽整体上方居中。
     *
     * <p>只算<b>面板相对</b>坐标（与 {@link #applyTabLayout()} 传给菜单的 Slot.x/y 同一套），
     * 在 {@code super.init()} 之前调用也没问题。内容区上下边界取页签条下沿到背包网格上沿。
     * 武器槽宽 18、普通网格 4 列 × 2 行（列步进 18、行步进 22），武器槽与普通网格整体在竖直方向居中，
     * 水平方向以背包栏位中心线为轴（不是按含右侧特殊/赋能槽的整组居中）。特殊槽/赋能槽贴在普通网格右侧：
     * 赋能槽与第一行同高、特殊槽与第二行同高。属性栏左对齐、顶部与武器槽同高。</p>
     */
    private void layoutModPage() {
        int top = CONTENT_TOP;
        int contentBottom = this.invGridY - GAP;
        int cy = (top + contentBottom) / 2;

        // 左侧属性列：贴面板左内边距起排，右缘一直用到「改装页右移后的背包网格」左缘前的 GAP 呼吸位。
        // 背包与模块一起右移 24px，属性栏因此比居中布局多出同样的整列宽度，长属性名和百分比数值可完整显示；
        // 只有面板极窄时才收窄，极端情况下属性名由 renderModStats 截断，数值始终右对齐。
        this.modStatsX = PAD;
        this.modStatsW = Math.max(36, this.modInventoryX() - GAP - this.modStatsX);

    // 属性栏从页签条正下方开始，一直延伸到整个面板底部内边距；武器/槽位群仍按内容区居中，互不绑定。
    // 属性条目超过可视行数时不截断、不显示「另有 N 项」，由 renderModStats 的滚动窗口 + 滚轮全部展示。
    this.modStatsY = top;
    this.modStatsH = Math.max(12, this.panelH - PAD - this.modStatsY);

        // 槽位面板模块：每个生效模块按唯一 order 独占一页；单模块自身超出固定视口时 resolvePages 立即抛出
        // 带 id/尺寸/视口诊断的 IllegalStateException，绝不缩小或滚动。旧 resolve/atScroll 仅保留兼容，界面不再使用。
        WeaponModPanelPages pages = NativePanels.resolve(tab, this.modPanelFrame());
        this.modPanelPages = pages;
        // 缩放/模块集合变化：页码夹进 [0, pageCount-1]；重开新界面与切走再回改装页在各自入口复位到 0。
        this.modModulePage = pages.clampPage(this.modModulePage);
        WeaponModPanelResolution resolution = pages.page(this.modModulePage);
        this.modPanelResolution = resolution;
        this.modWeaponX = resolution.weaponX();
        this.modWeaponY = resolution.weaponY();
        this.modStatsX = resolution.statsX();
        this.modStatsY = resolution.statsY();
        // 左侧属性列不得被任何模块盒/模块内容遮住：在所有页模块盒子最左缘之前留 GAP 结束。
        int statsRightLimit = pages.leftmostModuleX() - GAP;
        this.modStatsW = Math.max(36, Math.min(resolution.statsW(), statsRightLimit - this.modStatsX));
        this.modStatsH = resolution.statsH();
    }

    /** 改装页解析框架：显式传入右移后的背包左缘，使 frame.modInventoryX() 与界面下发的玩家背包 X 完全一致。 */
    private WeaponModPanelFrame modPanelFrame() {
        return WeaponModPanelFrame.withModInventoryX(this.panelW, this.panelH, this.modInventoryX(),
                this.invGridY, this.hotbarY);
    }

    /** 当前界面状态的槽位面板视图（每帧/每次输入按最新字段构造只读快照）。 */
    private WeaponModPanelView buildPanelView() {
        WeaponModPanelResolution resolution = this.modPanelResolution;
        if (resolution == null) {
            resolution = NativePanels.resolve(tab, this.modPanelFrame()).page(this.modModulePage);
        }
        return new WeaponModPanelView(this.menu, this.font, this.leftPos, this.topPos,
                this.panelW, this.panelH, this.modInventoryX(), this.tab, resolution);
    }

    /** 菜单下标是否属于「已认领且模块布局生效」的改装位（库跳过它的默认槽框/物品绘制，交给模块自己画）。 */
    private boolean isModuleOwnedSlot(int menuIndex) {
        if (!panelTab() || this.modPanelResolution == null
                || !this.modPanelResolution.isCustomLayoutActive()) {
            return false;
        }
        int ordinal = menuIndex - (menu.hostIndex() + 1);
        if (ordinal < 0 || !this.modPanelResolution.isModuleOwned(ordinal)) {
            return false;
        }
        // 只有实现客户端子接口的认领模块才自绘槽框/物品；仅 common 注册的模块仍由库按模块坐标走默认槽位绘制
        return this.modPanelResolution.ownerOf(ordinal) instanceof ClientWeaponModPanelModule;
    }

    /** 当前融合等级显示偏移（库默认 0；内容模组可覆盖为 1）。只在呈现边界使用，内部值不变。 */
    private static int displayRankOffset() {
        return EngineSettings.displayRankOffset();
    }

    /**
     * 行内布局：左右各留 {@link #ROW_SIDE_PAD}，依次是「图标 + 名称列 … 单价列 … −/数量/＋ + 总计」。
     * 单价列与数量列的中心按行宽的百分比定位（{@link #UNIT_CENTER_PCT} / {@link #QTY_CENTER_PCT}），
     * 名称列只吃「名称起点到单价列左缘」这段，总计列居中在剩下那块价格区里，
     * 所以四列的位置只跟面板宽度有关，不随商品名长短或数量位数变化。
     */
    private int contentLeft() {
        return ROW_SIDE_PAD;
    }

    /** 名称列宽度：名称起点到单价列左缘，夹在 40..{@link #NAME_COL_W}。 */
    private int nameColW() {
        return Mth.clamp(this.unitCenterX() - UNIT_COL_W / 2 - UNIT_GAP - this.nameX(), 40, NAME_COL_W);
    }

    /** 商品列表行区（相对面板）的顶部 Y：列表区顶部 + 表头占的高度。 */
    private int listRowsTop() {
        return this.listY + LIST_HEADER_H;
    }

    // ── 出售页的几条水平线（面板相对坐标） ──

    /** 标题行（「待售」/ 合计 / 出售按钮）的顶部。 */
    private int sellTitleY() {
        return CONTENT_TOP;
    }

    /** 待售表头行（名称 | 价值）的顶部。 */
    private int sellHeaderY() {
        return this.sellTitleY() + SELL_TITLE_H + SELL_TITLE_GAP;
    }

    /** 待售行区的顶部。 */
    private int sellRowsTop() {
        return this.sellHeaderY() + CART_HEADER_H;
    }

    /** 出售按钮左边界：贴面板右缘内缩一个留白。 */
    private int sellButtonX() {
        return this.panelW - PAD - SELL_BTN_W;
    }

    /** 待售行区滚动条轨道高度：与购物车同一条算法（末行分隔线不算行本身）。 */
    private int sellTrackH() {
        return Math.max(1, this.sellRowsDrawn() * this.sellRowH - 1);
    }

    /** 待售区实际画出来的行数。 */
    private int sellRowsDrawn() {
        return Math.max(1, Math.min(this.sellVisible, Math.max(1, this.sellLines.size())));
    }

    /** 名称文字左边界（相对行）。 */
    private int nameX() {
        return this.contentLeft() + NAME_LEAD_W;
    }

    /** 两张表共用的名称列宽度。 */
    private int tableNameW() {
        return this.nameColW();
    }

    /** 单价列的竖直轴：按行宽百分比定位，并夹在「名称最小宽度之后」与「步进器左侧」之间。 */
    private int unitCenterX() {
        int wanted = this.rowW * UNIT_CENTER_PCT / 100;
        int min = this.nameX() + 40 + UNIT_COL_W / 2 + UNIT_GAP;
        int max = this.clusterLeft() - 8 - UNIT_COL_W / 2;
        return Mth.clamp(wanted, min, Math.max(min, max));
    }

    /** 数量列的竖直轴：就是步进器里数量格的中心。 */
    private int qtyCenterX() {
        return this.qtyX() + QTY_W / 2;
    }

    /** 总计列的竖直轴：价格区的中心。 */
    private int totalCenterX() {
        return this.priceLeft() + this.priceWidth() / 2;
    }

    /** 价格区宽度（行右缘到价格区左边界）。 */
    private int priceWidth() {
        return Math.max(12, this.rowW - ROW_SIDE_PAD - this.priceLeft());
    }

    /** 「− 数量 ＋」控件块的左边界：数量格中心按行宽百分比定位，整块跟着它走。 */
    private int clusterLeft() {
        int wanted = this.rowW * QTY_CENTER_PCT / 100 - STEP_W / 2;
        int min = this.nameX() + 40 + UNIT_COL_W + UNIT_GAP + 8;
        int max = this.rowW - ROW_SIDE_PAD - PRICE_MIN_W - PRICE_GAP - STEP_W;
        return Mth.clamp(wanted, min, Math.max(min, max));
    }

    /** 价格区左边界。 */
    private int priceLeft() {
        return this.clusterLeft() + STEP_W + PRICE_GAP;
    }

    private int minusX() {
        return clusterLeft();
    }

    private int qtyX() {
        return this.clusterLeft() + STEP_BTN_W + 2;
    }

    private int plusX() {
        return this.qtyX() + QTY_W + 2;
    }

    /**
     * 绘制顺序：先画自己抬高层级的内容（面板、列表、购物车），再交给容器渲染控件，
     * 最后画提示框。每一段切换层级前都 flush 一次，保证批次按层输出。
     */
    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // 固定 512×320 面板放不进当前画布：不裁切、不缩放内部几何、不抛异常/不断连，只画清楚的调缩放提示。
        if (!this.canvasFitsFixedPanel()) {
            this.renderCanvasTooSmallNotice(guiGraphics);
            return;
        }
        this.frameMouseX = mouseX;
        this.frameMouseY = mouseY;
        this.paint.bind(guiGraphics);
        this.refreshFilterIfNeeded();
        // 每页只有自己的行区参与命中，否则另一页的悬停高亮会画到当前页的坐标上
        this.hoveredRow = this.isBuyTab() ? this.rowAt(mouseX, mouseY) : -1;
        if (this.tab == TeshinShopMenu.TAB_SELL) {
            this.refreshSellLines();
            this.hoveredSellRow = this.sellRowAt(mouseX, mouseY);
        } else {
            this.hoveredSellRow = -1;
        }
        if (this.buyButton != null) {
            this.buyButton.active = !this.cart.isEmpty() && this.canAfford(this.cartCosts());
        }
        // 强化页：栏位内容可能被服务端改（升级成功只改 NBT），每帧比对一次快照再定控件
        if (this.tab == TeshinShopMenu.TAB_UPGRADE) {
            this.syncUpgradeState();
        }
        // 改装页：武器格内容变化（放入/取出/替换武器）后按 hasWeapon 重新摆放 8 个改装位
        if (panelTab()) {
            boolean hasWeapon = !this.menu.panelStack().isEmpty();
            if (hasWeapon != this.modLayoutHasWeapon) {
                this.applyTabLayout();
            }
        }

        guiGraphics.flush();
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0.0D, 0.0D, CONTENT_Z);
        this.renderPanel(guiGraphics);
        this.renderTabs(guiGraphics, mouseX, mouseY);
        if (this.isBuyTab()) {
            this.renderRows(guiGraphics);
            this.renderScrollbar(guiGraphics);
            this.renderCart(guiGraphics);
            this.renderCartScrollbar(guiGraphics);
            this.renderFooter(guiGraphics);
        } else if (this.tab == TeshinShopMenu.TAB_SELL) {
            this.renderSellRows(guiGraphics);
            this.renderSellScrollbar(guiGraphics);
        } else if (this.tab == TeshinShopMenu.TAB_UPGRADE) {
            this.renderUpgradePage(guiGraphics);
        } else if (panelTab()) {
            this.renderModPage(guiGraphics);
        }
        guiGraphics.flush();
        guiGraphics.pose().popPose();

        // 槽位底图必须画在面板之上、但必须早于 super.render()：原版在 render() 末尾以相对 z=232
        // 画鼠标携带的物品且整个过程关闭深度测试，若手绘槽位放在 super.render() 之后，槽位底图/图标
        // 会盖住正被拖着走的物品。先画手绘槽位，再交给 super.render()，携带物品自然位于最上层。
        //
        // 这里不用 AbstractContainerScreen 的槽位渲染（1.20.1 没有可直接调用的
        // renderSlot(GuiGraphics, Slot)），而是自己补：格子底 + 物品 + 数量装饰 + 悬停高亮。
        // 本类 renderBg 是空的，原版那层槽位贴图本来就不会出现，所以手动画与整体风格更一致。
        //
        // 循环走整个 slots 列表（含第 41 号升级栏位）：屏外的槽 x/y 是 -10000，直接跳过即可，
        // 这样强化页的栏位不需要再单独写一份「画格子」的代码。
        if (!this.isBuyTab()) {
            guiGraphics.flush();
            guiGraphics.pose().pushPose();
            guiGraphics.pose().translate(0.0D, 0.0D, WIDGET_Z);
            int relX = mouseX - this.leftPos;
            int relY = mouseY - this.topPos;
            boolean moduleClipActive = false;
            try {
                for (int i = 0; i < this.menu.slots.size(); i++) {
                    Slot slot = this.menu.slots.get(i);
                    boolean installedModSlot = panelTab()
                            && i > menu.hostIndex() && i <= menu.hostIndex() + (nativeTab()
                            ? TeshinPages.nativePage(menu.context().pageId()).slots().size() : TeshinShopMenu.modSlotCount());
                    int moduleOrdinal = -1;
                    if (installedModSlot) {
                        moduleOrdinal = i - menu.hostIndex() - 1;
                        // 模块区只显示在滚动视口内：从第一个改装位开始启用裁剪，模块前景稍后在同一裁剪内绘制。
                        // 切换裁剪前先 flush，避免此前缓冲的背包/武器格绘制被一并裁掉。
                        if (!moduleClipActive && this.modPanelResolution != null) {
                            guiGraphics.flush();
                            this.enableModViewportScissor(guiGraphics);
                            moduleClipActive = true;
                        }
                        // 被槽位面板模块认领且本次布局生效的改装位：库跳过默认槽框/物品绘制，由模块在 renderForeground 自绘；
                        // 真实 Slot 对象仍按完整可见性摆在滚动后的坐标上，原版点击/拖拽/容器同步不受影响。
                        if (this.isModuleOwnedSlot(i)) {
                            continue;
                        }
                    }
                    int sx;
                    int sy;
                    if (installedModSlot) {
                        // 未被任何模块认领、由库默认模块放入托盘的槽位：按滚动后的解析坐标自绘（裁剪只露出视口内部分）。
                        if (this.modPanelResolution == null) {
                            continue;
                        }
                        sx = this.modPanelResolution.slotX(moduleOrdinal);
                        sy = this.modPanelResolution.slotY(moduleOrdinal);
                        if (sx == WeaponModPanelResolution.HIDDEN_COORD || sy == WeaponModPanelResolution.HIDDEN_COORD
                                || sy + WeaponModSlotGroup.SLOT_SIZE <= this.modPanelResolution.viewportTop()
                                || sy >= this.modPanelResolution.viewportBottom()) {
                            continue;
                        }
                    } else {
                        // 护甲 / 副手与购买页的槽位仍在屏外，跳过即可
                        if (slot.x <= -1000 || slot.y <= -1000) {
                            continue;
                        }
                        sx = slot.x;
                        sy = slot.y;
                    }
                    boolean hovered = relX >= sx - 1 && relX < sx + 17 && relY >= sy - 1 && relY < sy + 17;
                    if (installedModSlot) {
                        // 与真实 Slot 的交互范围一致：只有完整落在视口内的槽位才响应悬停。
                        hovered = hovered && this.modPanelResolution.isSlotInViewport(moduleOrdinal);
                    }
                    // 自绘纹理槽位：实心底色 + 1px 外描边；悬停换金边并在外缘垫一圈能量蓝辉光。
                    int ax = this.leftPos + sx - 1;
                    int ay = this.topPos + sy - 1;
                    if (hovered) {
                        this.paint.fillRect(new GuiRect(ax - 1, ay - 1, 20, 20),
                                withAlpha(COLOR_ENERGY_BLUE, 60));
                    }
                    WeaponModSlotGroup group = groupForSlot(i);
                    int fill;
                    int border;
                    if (group != null) {
                        // 槽组颜色来自注册定义（WeaponModSlotGroup），扩展注册的槽组自动获得自己的配色
                        fill = hovered ? group.hoverFillColor() : group.fillColor();
                        border = hovered ? group.hoverBorderColor() : group.borderColor();
                    } else if (hovered) {
                        fill = COLOR_ROW_HOVER;
                        border = COLOR_ACCENT_GOLD;
                    } else {
                        fill = COLOR_SLOT_PLAYER_BG;
                        border = COLOR_SLOT_BORDER;
                    }
                    this.paint.rectAndBorder(new GuiRect(ax, ay, 18, 18), fill, border);
                    // 槽组可选的内部底图：铺在纯色内区之上、物品图标之下，完整源图（旧版槽底图为
                    // 256×256）缩放到 18×18 的框内区域。边框/悬停辉光仍由上面的颜色纹理负责。
                    ResourceLocation slotTexture = group == null ? null : group.texture();
                    if (slotTexture != null) {
                        // 先提交已缓冲的纯色底/边框，再立即绘制槽组底图；底图位于物品图标之下。
                        guiGraphics.flush();
                        guiGraphics.blit(slotTexture, ax, ay, 18, 18, 0.0F, 0.0F, 256, 256, 256, 256);
                    }
                    ItemStack stack = slot.getItem();
                    if (!stack.isEmpty()) {
                        guiGraphics.renderItem(stack, this.leftPos + sx, this.topPos + sy);
                        guiGraphics.renderItemDecorations(this.font, stack, this.leftPos + sx, this.topPos + sy);
                    }
                }
                // 槽位面板模块前景：仍在 WIDGET_Z 层内、未认领槽位与物品之后、光标携带物（232）之下；
                // 与已认领槽位共用同一滚动视口裁剪，模块按滚动后的盒子坐标自绘，视口外部分不显示。
                if (panelTab() && hasPanelModules()) {
                    if (!moduleClipActive && this.modPanelResolution != null) {
                        guiGraphics.flush();
                        this.enableModViewportScissor(guiGraphics);
                        moduleClipActive = true;
                    }
                    if (this.modPanelResolution != null) {
                        // 分页解析只激活当前页模块；分发器只把绘制/输入交给激活模块，其它模块不画也不可点。
                        ClientWeaponModPanelModules.renderForeground(guiGraphics, this.buildPanelView(),
                                mouseX, mouseY, partialTick);
                        this.renderModuleFrames(guiGraphics);
                    }
                }
                if (moduleClipActive) {
                    // 关闭裁剪前提交裁剪区内的立即/缓冲绘制，保证后续 super.render 的背包/携带物不被裁剪。
                    guiGraphics.flush();
                    guiGraphics.disableScissor();
                    moduleClipActive = false;
                }
                guiGraphics.flush();
            } finally {
                if (moduleClipActive) {
                    guiGraphics.disableScissor();
                }
                guiGraphics.pose().popPose();
            }
        }

        // 注意：不要在这里把 hoveredSlot 置空——super.render() 内部每帧都会重算它。
        // 原版槽位/控件与鼠标携带物品在 super.render() 中绘制，携带物品最后画、始终可见；
        // 强化页/改装页 tooltip 随后在 TOOLTIP_Z 上再画，不会被手绘层压住。
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.renderHoverTooltip(guiGraphics, mouseX, mouseY);
        // 槽位面板模块：库的悬停提示之后依次是模块提示、模块覆盖层（弹层自行抬 z）
        if (panelTab() && hasPanelModules() && this.modPanelResolution != null) {
            WeaponModPanelView panelView = this.buildPanelView();
            ClientWeaponModPanelModules.renderTooltip(guiGraphics, panelView, mouseX, mouseY);
            ClientWeaponModPanelModules.renderOverlay(guiGraphics, panelView, mouseX, mouseY, partialTick);
        }
    }

    /**
     * 给本页每个生效模块的完整分配区域描一圈 1px 金色外框。库统一绘制，不写入任何模组业务；
     * 外框贴着模块盒子外侧，不占用模块内部坐标，也不参与鼠标命中。相邻模块之间由
     * {@link WeaponModPanelModules#MODULE_GAP} 留出空隙，使两圈金边彼此分开。
     */
    private void renderModuleFrames(GuiGraphics guiGraphics) {
        if (!panelTab() || this.modPanelResolution == null
                || !this.modPanelResolution.isCustomLayoutActive()
                || !com.xlxyvergil.xlvlib.config.LibConfig.showWeaponModPanelModuleFrame()) {
            return;
        }
        for (WeaponModPanelModuleBox box : this.modPanelResolution.moduleBoxes().values()) {
            int left = this.leftPos + box.x() - 1;
            int top = this.topPos + box.y() - 1;
            int right = this.leftPos + box.x() + box.width() + 1;
            int bottom = this.topPos + box.y() + box.height() + 1;
            // 四条 1px 外边：填充区间右/下为开区间，四角由上下横边覆盖。
            guiGraphics.fill(left, top, right, top + 1, COLOR_MODULE_FRAME);
            guiGraphics.fill(left, bottom - 1, right, bottom, COLOR_MODULE_FRAME);
            guiGraphics.fill(left, top + 1, left + 1, bottom - 1, COLOR_MODULE_FRAME);
            guiGraphics.fill(right - 1, top + 1, right, bottom - 1, COLOR_MODULE_FRAME);
        }
    }

    /**
     * 当前页模块的视口裁剪（纵向为面板相对的 {@code [viewportTop, viewportBottom)}，横向限在面板左右边界内）。
     * 分页解析已保证整个模块盒完整落在视口内，因此不会裁掉任何模块内容；仅作通用安全边界，调用方负责 flush。
     */
    private void enableModViewportScissor(GuiGraphics guiGraphics) {
        if (this.modPanelResolution == null) {
            return;
        }
        int left = this.leftPos;
        int top = this.topPos + this.modPanelResolution.viewportTop();
        int right = this.leftPos + this.panelW;
        int bottom = this.topPos + this.modPanelResolution.viewportBottom();
        guiGraphics.enableScissor(left, top, right, bottom);
    }

    /** 当前 GUI 画布是否放得下固定 {@value #FIXED_PANEL_W}×{@value #FIXED_PANEL_H} 面板。 */
    private boolean canvasFitsFixedPanel() {
        return this.width >= FIXED_PANEL_W && this.height >= FIXED_PANEL_H;
    }

    /**
     * 画布小于固定面板时的最小策略：不绘制会被裁切的商店面板/槽位/控件，不弹异常、不断开连接；
     * 只在画布内居中显示清楚的标题、所需/当前尺寸与「调低界面缩放」提示。Esc 仍由原版正常关闭界面。
     */
    private void renderCanvasTooSmallNotice(GuiGraphics guiGraphics) {
        int sw = Math.max(1, this.width);
        int sh = Math.max(1, this.height);
        guiGraphics.fill(0, 0, sw, sh, 0xC810141A);
        int boxW = Math.max(120, Math.min(sw - 8, 420));
        int maxTextW = Math.max(60, boxW - 24);
        Component title = Component.translatable("xlvlib.shop.canvas_too_small.title");
        List<FormattedCharSequence> need = this.font.split(Component.translatable(
                "xlvlib.shop.canvas_too_small.need", FIXED_PANEL_W, FIXED_PANEL_H, this.width, this.height), maxTextW);
        List<FormattedCharSequence> hint = this.font.split(Component.translatable(
                "xlvlib.shop.canvas_too_small.hint"), maxTextW);
        int boxH = 12 + 4 + (need.size() + hint.size()) * 10 + 12;
        int boxX = (sw - boxW) / 2;
        int boxY = Math.max(2, (sh - boxH) / 2);
        guiGraphics.fill(boxX - 1, boxY - 1, boxX + boxW + 1, boxY + boxH + 1, COLOR_PANEL_FRAME);
        guiGraphics.fill(boxX, boxY, boxX + boxW, boxY + boxH, 0xFFF8F2E2);
        int y = boxY + 7;
        guiGraphics.drawString(this.font, title, boxX + (boxW - this.font.width(title)) / 2, y, COLOR_PRICE, false);
        y += 14;
        for (FormattedCharSequence line : need) {
            guiGraphics.drawString(this.font, line, boxX + 12, y, COLOR_TEXT, false);
            y += 10;
        }
        y += 2;
        for (FormattedCharSequence line : hint) {
            guiGraphics.drawString(this.font, line, boxX + 12, y, COLOR_TEXT_DIM, false);
            y += 10;
        }
    }

    /** 库内置改装模块上方、与武器栏平行时的分页按钮 Y（面板相对）。 */
    private int modPageButtonY() {
        return WeaponModPanelFrame.CONTENT_TOP + WeaponModPanelFrame.WEAPON_SLOT_SIZE - MOD_PAGE_BTN_H;
    }

    /** 分页按钮锚定到第一页的库内置模块（order 最小者）右上缘；找不到时退回面板右上内边距。 */
    private int modPageAnchorRight() {
        WeaponModPanelPages pages = this.modPanelPages;
        if (pages != null && !pages.isEmpty()) {
            WeaponModPanelResolution firstPage = pages.page(0);
            if (firstPage != null && !firstPage.moduleBoxes().isEmpty()) {
                WeaponModPanelModuleBox box = firstPage.moduleBoxes().values().iterator().next();
                return box.x() + box.width();
            }
        }
        return this.panelW - PAD;
    }

    /** 内置模块上方「<」按钮的 X（面板相对）；「>」在其右侧。 */
    private int modPagePrevX() {
        return this.modPageNextX() - MOD_PAGE_BTN_W - MOD_PAGE_BTN_GAP;
    }

    private int modPageNextX() {
        return this.modPageAnchorRight() - MOD_PAGE_BTN_W;
    }

    /** 按模块 order 循环切页：delta<0 上一页（首页→末页），delta>0 下一页（末页→首页）；单模块保持不动。 */
    private void cycleModModulePage(int delta) {
        WeaponModPanelPages pages = this.modPanelPages;
        if (pages == null || pages.pageCount() <= 1) {
            return;
        }
        int target = delta < 0 ? pages.previousPage(this.modModulePage) : pages.nextPage(this.modModulePage);
        if (target == this.modModulePage) {
            return;
        }
        this.modModulePage = target;
        // 新页的解析只激活本页模块；同步重排真实 Slot，使其它模块槽位全部落到 HIDDEN_COORD。
        this.modPanelResolution = pages.page(target);
        if (panelTab()) {
            this.applyTabLayout();
        }
    }

    /** 仅多页时命中内置模块上方的 < / >：左键切页并返回 true；单页隐藏且不拦截点击。 */
    private boolean handleModPageArrowClick(double mouseX, double mouseY, int button) {
        if (button != 0 || !panelTab()
                || this.modPanelPages == null || this.modPanelPages.pageCount() <= 1) {
            return false;
        }
        if (this.inside(mouseX, mouseY, this.modPagePrevX(), this.modPageButtonY(), MOD_PAGE_BTN_W, MOD_PAGE_BTN_H)) {
            this.cycleModModulePage(-1);
            return true;
        }
        if (this.inside(mouseX, mouseY, this.modPageNextX(), this.modPageButtonY(), MOD_PAGE_BTN_W, MOD_PAGE_BTN_H)) {
            this.cycleModModulePage(1);
            return true;
        }
        return false;
    }

    /** 仅在模块装不进一页（pageCount > 1）时，于内置模块上方画可点的 < / > 按钮。 */
    private void renderModPageArrows(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        WeaponModPanelPages pages = this.modPanelPages;
        if (!panelTab() || pages == null || pages.pageCount() <= 1) {
            this.modPagePrevHoverAnim = 0f;
            this.modPageNextHoverAnim = 0f;
            return;
        }
        this.modPagePrevHoverAnim = this.renderModPageArrow(guiGraphics, mouseX, mouseY,
                this.modPagePrevX(), "<", true, this.modPagePrevHoverAnim);
        this.modPageNextHoverAnim = this.renderModPageArrow(guiGraphics, mouseX, mouseY,
                this.modPageNextX(), ">", true, this.modPageNextHoverAnim);
    }

    private float renderModPageArrow(GuiGraphics guiGraphics, int mouseX, int mouseY, int x, String symbol,
                                     boolean enabled, float anim) {
        boolean hovered = enabled && this.inside(mouseX, mouseY, x, this.modPageButtonY(), MOD_PAGE_BTN_W, MOD_PAGE_BTN_H);
        anim = approach(anim, hovered ? 1f : 0f);
        int ax = this.leftPos + x;
        int ay = this.topPos + this.modPageButtonY();
        if (enabled) {
            this.drawGlow(guiGraphics, ax, ay, MOD_PAGE_BTN_W, MOD_PAGE_BTN_H, COLOR_ENERGY_BLUE, anim);
        }
        this.paint.rectAndBorder(new GuiRect(ax, ay, MOD_PAGE_BTN_W, MOD_PAGE_BTN_H),
                enabled ? (anim > 0.5f ? COLOR_ROW_HOVER : COLOR_ROW) : 0xFFE7E1D0,
                enabled ? (anim > 0.02f ? COLOR_ACCENT_GOLD : COLOR_FRAME) : COLOR_FRAME);
        if (enabled) {
            float e = ease01(anim);
            if (e > 0.02f) {
                this.paint.fillRect(new GuiRect(ax + 1, ay + 1, MOD_PAGE_BTN_W - 2, MOD_PAGE_BTN_H - 2),
                        withAlpha(COLOR_ROW_HOVER, (int) (e * 255)));
            }
            guiGraphics.fill(ax + 2, ay + MOD_PAGE_BTN_H - 2, ax + MOD_PAGE_BTN_W - 2,
                    ay + MOD_PAGE_BTN_H - 1, COLOR_ACCENT_GOLD);
        }
        this.drawCentered(guiGraphics, Component.literal(symbol), ax + MOD_PAGE_BTN_W / 2,
                ay + (MOD_PAGE_BTN_H - 8) / 2, enabled ? COLOR_TEXT : COLOR_TEXT_DIM, true);
        return anim;
    }

    /** tab 条：自绘底色/1px 外框 + 选中金色下划线（带扫光）+ 悬停能量蓝辉光（QUAD_IN_OUT 缓动）；文字居中。 */
    private void renderTabs(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        for (int i = 0; i < tabCount; i++) {
            int x = this.leftPos + this.tabX[i];
            int y = this.topPos + this.tabTop;
            int w = this.tabW[i];
            boolean selected = this.tab == tabAt(i);
            boolean hovered = this.inside(mouseX, mouseY, this.tabX[i], this.tabTop, w, this.tabH);
            this.tabHoverAnim[i] = approach(this.tabHoverAnim[i], hovered ? 1f : 0f);
            // 悬停辉光（能量蓝）垫在页签后面；选中态本身已高亮，辉光减半避免过曝
            this.drawGlow(guiGraphics, x, y, w, this.tabH - 1, COLOR_ENERGY_BLUE,
                    this.tabHoverAnim[i] * (selected ? 0.5f : 1f));
            this.paint.rectAndBorder(new GuiRect(x, y, w, this.tabH - 1),
                    selected ? COLOR_ROW_SELECTED : COLOR_ROW, selected ? COLOR_ACCENT_GOLD : COLOR_FRAME);
            guiGraphics.fill(x, y + this.tabH - 1, x + w, y + this.tabH, COLOR_ROW_LINE);
            if (selected) {
                // 选中页签底部一条金色下划线 + 来回扫动的高光
                guiGraphics.fill(x + 2, y + this.tabH - 2, x + w - 2, y + this.tabH - 1,
                        COLOR_ACCENT_GOLD);
                this.drawSweepGlint(guiGraphics, x + 2, y + this.tabH - 2, w - 4,
                        COLOR_ACCENT_GOLD_BRIGHT, 2600L, 24);
            }
            int color = selected ? COLOR_TEXT : COLOR_TEXT_DIM;
            int maxTextW = Math.max(4, w - 4);
            String[] lines = this.tabLines[i];
            if (lines.length <= 1) {
                String label = lines.length == 0 ? "" : font.plainSubstrByWidth(lines[0], maxTextW);
                this.drawCentered(guiGraphics, Component.literal(label), x + w / 2,
                        y + (this.tabH - 8) / 2, color, true);
            } else {
                for (int line = 0; line < lines.length; line++) {
                    String text = font.plainSubstrByWidth(lines[line], maxTextW);
                    this.drawCentered(guiGraphics, Component.literal(text), x + w / 2,
                            y + TAB_TWO_LINE_TEXT_Y + line * TAB_TWO_LINE_LINE_STEP, color, true);
                }
            }
        }
        this.renderModPageArrows(guiGraphics, mouseX, mouseY);
    }

    /** 面板在 render() 的分层里自己画，这里留空。 */
    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
    }

    private void renderPanel(GuiGraphics guiGraphics) {
        int x = this.leftPos;
        int y = this.topPos;
        // 暖金外框（1px 外描边）+ 象牙白→珍珠竖直渐变浅底（原版 fillGradient）
        this.paint.strokeRect(new GuiRect(x, y, this.panelW, this.panelH), 1f, COLOR_PANEL_FRAME);
        this.paint.fillGradient(new GuiRect(x, y, this.panelW, this.panelH),
                COLOR_PANEL_TOP, COLOR_PANEL_BOTTOM, GuiGradientDirection.TOP_TO_BOTTOM);
        // 顶部金色强调线 + 四角 L 形饰角，点出奥罗金质感
        guiGraphics.fill(x, y, x + this.panelW, y + 1, COLOR_ACCENT_GOLD);
        int arm = 6;
        int c = COLOR_ACCENT_GOLD_BRIGHT;
        guiGraphics.fill(x, y, x + arm, y + 1, c);
        guiGraphics.fill(x, y, x + 1, y + arm, c);
        guiGraphics.fill(x + this.panelW - arm, y, x + this.panelW, y + 1, c);
        guiGraphics.fill(x + this.panelW - 1, y, x + this.panelW, y + arm, c);
        guiGraphics.fill(x, y + this.panelH - 1, x + arm, y + this.panelH, c);
        guiGraphics.fill(x, y + this.panelH - arm, x + 1, y + this.panelH, c);
        guiGraphics.fill(x + this.panelW - arm, y + this.panelH - 1, x + this.panelW, y + this.panelH, c);
        guiGraphics.fill(x + this.panelW - 1, y + this.panelH - arm, x + this.panelW, y + this.panelH, c);
        // 头部 animated 辉光：一段暖金高光沿顶线来回扫动（缓动曲线），克制不抢戏
        this.drawSweepGlint(guiGraphics, x + arm, y, this.panelW - arm * 2, COLOR_ACCENT_GOLD_BRIGHT, 3200L, 46);
    }

    /** 不画原版的「玩家背包」标签。 */
    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
    }

    /** 面板之外的边带保持全透明：不要原版的暗色遮罩/模糊，直接看到世界。 */
    @Override
    public void renderBackground(GuiGraphics guiGraphics) {
    }

    // ── 改装页 ──

    /**
     * 改装页在 CONTENT 层的绘制：空武器时只留提示；有武器时在左侧列出全部已安装改装件聚合出的
     * 「武器属性加成」。
     *
     * <p>不再绘制武器名/武器类型/规则/已安装计数/已安装名单等说明文字。武器格与各改装位本身由
     * render() 里的通用槽位循环（WIDGET_Z）负责画，坐标与命中都在同一处；本方法所有坐标相对
     * {@code leftPos/topPos}，且已处于 CONTENT_Z 的 pose 中。</p>
     */
    private void renderModPage(GuiGraphics guiGraphics) {
        int lx = this.leftPos;
        int ty = this.topPos;
        ItemStack weapon = this.menu.panelStack();
        if (weapon.isEmpty()) {
            // 空武器：提示直接放在武器槽正下方，水平中心与武器槽中心线对齐。
            int textCenterX = lx + this.modWeaponX + 9;
            List<FormattedCharSequence> lines = this.font.split(
                    Component.translatable(nativeTab() ? "xlvlib.modding.native.empty" : "xlvlib.shop.mod.empty_weapon"),
                    Math.max(20, 2 * Math.min(this.modWeaponX + 9, this.panelW - this.modWeaponX - 9) - 2 * PAD));
            int y = ty + this.modWeaponY + 18 + 6;
            for (FormattedCharSequence line : lines) {
                guiGraphics.drawString(this.font, line, textCenterX - this.font.width(line) / 2, y, COLOR_TEXT_DIM, false);
                y += 9;
            }
            return;
        }

        this.renderModStats(guiGraphics, weapon);
    }

    /** One row of the left column: attribute identity, signed amount and its formatted display text. */
    private record StatRow(net.minecraft.world.entity.ai.attributes.Attribute attribute, double amount, String value) {
    }

    /** Stats shown on the current panel: native pages ask their adapter; weapons keep their existing collector. */
    private List<StatRow> panelStatRows() {
        List<StatRow> rows = new ArrayList<>();
        if (nativeTab()) {
            for (var stat : this.menu.panelStats()) {
                double amount = stat.amount();
                if (!Double.isFinite(amount) || amount == 0.0D) {
                    continue;
                }
                String value = switch (stat.format()) {
                    case FLAT -> Math.abs(amount - Math.rint(amount)) < 1.0e-6
                            ? String.format(Locale.ROOT, "%+.0f", amount)
                            : String.format(Locale.ROOT, "%+.2f", amount);
                    case PERCENT -> WeaponModStats.formatValue(stat.attribute(), amount);
                };
                rows.add(new StatRow(stat.attribute(), amount, value));
            }
            return rows;
        }
        for (var entry : WeaponModStats.collect(this.menu.weaponStack())) {
            rows.add(new StatRow(entry.attribute(), entry.amount(),
                    WeaponModStats.formatValue(entry.attribute(), entry.amount())));
        }
        return rows;
    }

    /**
     * 左侧属性加成列：标题 + 每项属性一行（名称左对齐、数值右对齐；正数墨绿、负数暗红）。
     * 数据来自 {@link WeaponModStats#collect(ItemStack)}，与主手属性事件走同一套宿主收集入口。
     */
    private void renderModStats(GuiGraphics guiGraphics, ItemStack weapon) {
        int x = this.leftPos + this.modStatsX;
        int right = x + this.modStatsW;
        int top = this.topPos + this.modStatsY;
        int bottom = top + this.modStatsH;
        int y = top;
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(x, y, 0.0D);
        guiGraphics.pose().scale(MOD_STATS_TITLE_SCALE, MOD_STATS_TITLE_SCALE, 1.0F);
        guiGraphics.drawString(this.font, Component.translatable(nativeTab()
                ? "xlvlib.modding.native.stats_title" : "xlvlib.shop.mod.stats_title"), 0, 0, COLOR_PRICE, false);
        guiGraphics.pose().popPose();
        y += 11;
        guiGraphics.fill(x, y, right, y + 1, COLOR_ACCENT_GOLD);
        y += 4;
        int rows = (bottom - y) / MOD_STATS_LINE_H;
        if (rows <= 0) {
            return;
        }

        List<StatRow> stats = panelStatRows();
        int maxScroll = Math.max(0, stats.size() - rows);
        this.modStatsScroll = Mth.clamp(this.modStatsScroll, 0, maxScroll);
        int start = this.modStatsScroll;
        int end = Math.min(stats.size(), start + rows);
        // 有滚动条时在右侧留出细槽与间距，属性名/数值仍不重叠
        int contentRight = maxScroll > 0 ? right - 5 : right;
        int rowsTop = y;
        // 正文按 100% 原版字号绘制（缩放系数 1.0）：名称与数值都用正常大小
        int localWidth = Math.max(12, (int) Math.floor((contentRight - x) / MOD_STATS_TEXT_SCALE));
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(x, rowsTop, 0.0D);
        guiGraphics.pose().scale(MOD_STATS_TEXT_SCALE, MOD_STATS_TEXT_SCALE, 1.0F);
        int localY = 0;
        for (int i = start; i < end; i++) {
            StatRow entry = stats.get(i);
            String name = Component.translatable(entry.attribute().getDescriptionId()).getString();
            String value = entry.value();
            int valueW = this.font.width(value);
            name = this.trim(name, Math.max(12, localWidth - valueW - 5));
            guiGraphics.drawString(this.font, name, 0, localY, COLOR_TEXT, false);
            int color = entry.amount() > 0.0D ? COLOR_STAT_GOOD : entry.amount() < 0.0D ? COLOR_BAD : COLOR_TEXT_DIM;
            guiGraphics.drawString(this.font, value, localWidth - valueW, localY, color, false);
            // 每个属性行自己的下划线：位于本行文字下方，并与下一行文字留出间距，逐行分隔便于横向对齐阅读
            int ruleY = localY + MOD_STATS_UNDERLINE_OFFSET;
            guiGraphics.fill(0, ruleY, localWidth, ruleY + MOD_STATS_UNDERLINE_THICKNESS,
                    withAlpha(COLOR_ACCENT_GOLD, 120));
            localY += MOD_STATS_ROW_ADVANCE;
        }
        guiGraphics.pose().popPose();
        if (maxScroll > 0) {
            // 不截断、不显示「另有 N 项」：视口固定，滚轮上下滑动查看全部属性；右侧细条指示当前位置
            int viewH = Math.max(1, bottom - rowsTop);
            int trackX = right - 1;
            guiGraphics.fill(trackX, rowsTop, trackX + 2, bottom, COLOR_ROW_LINE);
            // 与鼠标拖拽/滚轮共用 scrollThumb 几何，绘制位置与拖动换算完全一致
            int[] thumb = this.scrollThumb(rowsTop, viewH, stats.size(), rows, start);
            if (thumb != null) {
                guiGraphics.fill(trackX, thumb[0], trackX + 2, thumb[0] + thumb[1], COLOR_ACCENT_GOLD);
            }
        }
    }

    /**
     * 出售页：右键背包里的改装件 = 放进待售区；左键保持原版行为（拾取 / 放下 / 交换），
     * 玩家在出售页也能正常整理背包。购买页与屏外槽位不响应。
     *
     * <p>只有右键且该槽有物品时才转成「放入出售区」并直接 return，绝不把这次点击再交给原版
     * —— 否则服务端会把它当成一次普通拾取，跟随后到达的 ACTION_ADD 抢同一件物品。</p>
     */
    @Override
    protected void slotClicked(Slot slot, int slotId, int mouseButton, ClickType type) {
        if (!menu.ready()) return;
        if (nativeTab()) {
            if (type == ClickType.SWAP && mouseButton >= 0 && mouseButton <= 8) nativeClick(slot, Operation.HOTBAR, mouseButton);
            return;
        }
        // 改装页：武器格、8 个改装位与可见背包槽都是真实槽位，左/右键、数字键、F、拖拽全部放行给原版；
        // 一切拒绝由服务端 Slot.mayPlace → TeshinModSession.canInstall 完成。
        if (panelTab()) {
            super.slotClicked(slot, slotId, mouseButton, type);
            return;
        }
        // 强化页的升级栏位是真实暂存槽，不是「选中」语义：拾取 / 放下都按原版处理，
        // 服务端事务只在点「升级 / 取出」按钮时才发生（那种时候它读的是栏位里的物品本身，
        // 不像出售页那样需要和原版拾取抢同一件东西）。背包槽同理，允许正常整理。
        if (this.tab == TeshinShopMenu.TAB_UPGRADE) {
            super.slotClicked(slot, slotId, mouseButton, type);
            return;
        }
        boolean playerSlot = slotId >= TeshinShopMenu.PLAYER_START && slotId < TeshinShopMenu.PLAYER_END;
        if (this.tab == TeshinShopMenu.TAB_SELL && playerSlot) {
            if (mouseButton == 1 && slot != null && slot.hasItem()) {
                // getContainerSlot() 就是 Inventory 索引（对背包槽等于 slotId - PLAYER_START，但直接取更稳）
                WorkbenchNet.sendShopSell(ShopSellC2SPacket.ACTION_ADD, slot.getContainerSlot());
                return;
            }
            super.slotClicked(slot, slotId, mouseButton, type);
            return;
        }
        // 购买页的背包槽：不响应。购买页原本就靠这个空实现把背包槽的点击全部拦掉。
        // 出售区不再有菜单槽位，物品只能经服务端事务（ShopSellHandler）进出。
    }

    /**
     * 单价列：货币图标 + 价格数字，整体居中在列中心。
     *
     * <p>数据包允许每条商品用不同货币，所以图标按该行商品自己的货币画，
     * 玩家一眼能看出这一行要付什么。</p>
     *
     * @param centerX   单价列中心的屏幕 X
     * @param rowY      行顶边的屏幕 Y
     * @param rowHeight 行高
     */
    private void drawPrice(GuiGraphics guiGraphics, int centerX, int rowY, int rowHeight,
                           Item currency, int price, int color) {
        String label = Integer.toString(price);
        int iconSize = 16;
        int gap = 2;
        int textWidth = this.font.width(label);
        int totalWidth = iconSize + gap + textWidth;
        int startX = centerX - totalWidth / 2;
        int iconY = rowY + Math.max(0, (rowHeight - iconSize) / 2);
        guiGraphics.renderItem(new ItemStack(currency), startX, iconY);
        // 浅象牙底上投影字会读作虚影：与原 drawCentered 一样强制无投影
        guiGraphics.drawString(this.font, label, startX + iconSize + gap,
                rowY + (rowHeight - 8) / 2, color, false);
    }

    /**
     * 面板底部条：只保留一条分隔金线。
     *
     * <p>不再显示「需要支付」：金额在列表与预览里逐行带货币图标给出，底部再报一次没有意义。</p>
     */
    private void renderFooter(GuiGraphics guiGraphics) {
        int bandTop = this.topPos + this.panelH - CART_FOOTER_H;
        guiGraphics.fill(this.leftPos, bandTop, this.leftPos + this.panelW, bandTop + 1, COLOR_ACCENT_GOLD);
    }

    // ── 出售页 ──

    /**
     * 待售区：标题行（「待售」+ 合计 + 出售按钮）、表头（名称 | 价值）、一行行的待售明细。
     *
     * <p>行内容读 {@link #saleItems}（服务端列表的本地副本）。客户端没有任何可以「记住」待售物的
     * 状态：物品所有权只在服务端，副本每次都由 S2C 包整份替换，所以服务端清空 / 归还之后
     * 画面自然就是对的。</p>
     */
    private void renderSellRows(GuiGraphics guiGraphics) {
        int x0 = this.leftPos + this.listX;
        int w = this.rowW;

        // 标题行
        int titleY = this.topPos + this.sellTitleY();
        guiGraphics.drawString(this.font, Component.translatable("xlvlib.shop.sell.pending"), x0 + 4, titleY + 4,
                COLOR_PRICE, false);
        this.renderSellButton(guiGraphics, titleY);

        // 表头：列轴沿用购买页（名称列 + 价值列居中）
        int headerY = this.topPos + this.sellHeaderY() + 1;
        guiGraphics.drawString(this.font, Component.translatable("xlvlib.shop.sell.col_name"), x0 + this.nameX(),
                headerY, COLOR_TEXT_DIM, false);
        this.drawCentered(guiGraphics, Component.translatable("xlvlib.shop.sell.col_value"),
                x0 + this.totalCenterX(), headerY, COLOR_TEXT_DIM, false);

        int rowsTop = this.topPos + this.sellRowsTop();
        guiGraphics.fill(x0, rowsTop - 1, x0 + w, rowsTop, COLOR_ROW_LINE);

        if (this.sellLines.isEmpty()) {
            // 空待售区：把提示画在行区中央，比一整块空白更容易看懂下一步做什么
            Component hint = Component.translatable("xlvlib.shop.sell.empty");
            this.drawCentered(guiGraphics, hint, x0 + w / 2,
                    rowsTop + (this.sellVisible * this.sellRowH - 8) / 2, COLOR_TEXT_DIM, false);
            return;
        }

        for (int i = 0; i < this.sellVisible; i++) {
            int row = this.sellScroll + i;
            if (row >= this.sellLines.size()) {
                break;
            }
            ItemStack stack = this.sellStack(this.sellLines.get(row));
            if (stack.isEmpty()) {
                continue;
            }
            int y = rowsTop + i * this.sellRowH;
            guiGraphics.fill(x0, y, x0 + w, y + this.sellRowH - 1,
                    row == this.hoveredSellRow ? COLOR_ROW_HOVER : COLOR_ROW);
            guiGraphics.fill(x0, y + this.sellRowH - 1, x0 + w, y + this.sellRowH, COLOR_ROW_LINE);

            int iconY = y + (this.sellRowH - 16) / 2;
            int textY = y + (this.sellRowH - 8) / 2;
        guiGraphics.renderItem(stack, x0 + this.contentLeft() + 2, iconY);
        guiGraphics.drawString(this.font, this.trim(stack.getHoverName().getString(), this.tableNameW()),
                x0 + this.nameX(), textY, ShopDisplayRules.nameColor(stack), false);
            this.drawCentered(guiGraphics, Component.literal("+" + FusionUpgradeUtil.sellValue(stack)),
                    x0 + this.totalCenterX(), textY, COLOR_PRICE, true);
        }
    }

    /** 标题行右侧的「合计：N」与自绘的出售按钮（16px 高，没有可卖物品时置灰且点不动）。 */
    private void renderSellButton(GuiGraphics guiGraphics, int titleY) {
        int btnX = this.leftPos + this.sellButtonX();
        boolean enabled = this.hasSellItems();

        Component total = Component.translatable("xlvlib.shop.sell.total", this.sellTotal());
        guiGraphics.drawString(this.font, total,
                btnX - 6 - this.font.width(total), titleY + 4, COLOR_TEXT_DIM, false);

        boolean hovered = enabled && this.inside(this.frameMouseX, this.frameMouseY,
                this.sellButtonX(), this.sellTitleY(), SELL_BTN_W, SELL_BTN_H);
        this.sellBtnHoverAnim = approach(this.sellBtnHoverAnim, hovered ? 1f : 0f);
        this.drawActionButton(guiGraphics, btnX, titleY, SELL_BTN_W, SELL_BTN_H, enabled,
                this.sellBtnHoverAnim, Component.translatable("xlvlib.shop.sell.button"));
    }

    /**
     * 自绘 16×16 的「内融核心」图标：金色菱形 + 暗金内芯。
     *
     * <p>内融核心物品已经删除，池的数值没有物品图标可用，所以这里用两个菱形描出核心的轮廓。</p>
     */
    private void drawCoreIcon(GuiGraphics guiGraphics, int x, int y) {
        for (int dy = -7; dy <= 7; dy++) {
            int half = 7 - Math.abs(dy);
            guiGraphics.fill(x + 8 - half, y + 8 + dy, x + 8 + half + 1, y + 8 + dy + 1, COLOR_ACCENT_GOLD);
        }
        for (int dy = -3; dy <= 3; dy++) {
            int half = 3 - Math.abs(dy);
            guiGraphics.fill(x + 8 - half, y + 8 + dy, x + 8 + half + 1, y + 8 + dy + 1, 0xFF7A4A0E);
        }
    }

    /** 出售区列表第 {@code index} 项的物品（读本地副本；越界返回空栈，不抛异常）。 */
    private ItemStack sellStack(int index) {
        return index >= 0 && index < this.saleItems.size() ? this.saleItems.get(index) : ItemStack.EMPTY;
    }

    /**
     * 收到服务端下发的整份出售区列表：整份替换本地副本，并收敛滚动位置。
     *
     * <p>服务端每次增 / 删 / 出售后都会发一次，所以这里不做增量比对——整份替换天然不会留下
     * 幽灵行（旧的定长容器方案里靠扫描槽位压紧，现在没有空洞可压了）。</p>
     */
    public void onSaleList(List<ItemStack> items) {
        this.saleItems.clear();
        this.saleItems.addAll(items);
        this.refreshSellLines();
    }

    /** 按本地副本重建行下标列表（就是 0..size-1），并把滚动位置收敛进合法范围。 */
    private void refreshSellLines() {
        this.sellLines.clear();
        for (int i = 0; i < this.saleItems.size(); i++) {
            this.sellLines.add(i);
        }
        this.sellScroll = Mth.clamp(this.sellScroll, 0, Math.max(0, this.sellLines.size() - this.sellVisible));
    }

    private boolean hasSellItems() {
        for (ItemStack stack : this.saleItems) {
            if (!stack.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** 合计：按本地副本现算，仅用于显示（真正的结算在服务端）。 */
    private int sellTotal() {
        int total = 0;
        for (ItemStack stack : this.saleItems) {
            if (!stack.isEmpty()) {
                total += FusionUpgradeUtil.sellValue(stack) * stack.getCount();
            }
        }
        return total;
    }

    /** 出售页行区命中的行号（{@link #sellLines} 的位置）；没命中返回 -1。 */
    private int sellRowAt(double mouseX, double mouseY) {
        double rx = mouseX - (this.leftPos + this.listX);
        double ry = mouseY - (this.topPos + this.sellRowsTop());
        if (rx < 0.0D || rx >= this.listW || ry < 0.0D || ry >= this.sellVisible * this.sellRowH) {
            return -1;
        }
        int row = this.sellScroll + (int) (ry / this.sellRowH);
        return row < this.sellLines.size() ? row : -1;
    }

    /**
     * 出售页命中：出售按钮与滚动条用 <b>左键</b>（它们不搬运物品），
     * 待售行取回用 <b>右键</b>——与"右键放入"同键，避免左键在背包区误触丢物品。
     */
    private boolean handleSellPageClick(double mouseX, double mouseY, int button) {
        // 点击先于本帧渲染也必须是准的：自己先按当前列表内容重算一次行下标
        this.refreshSellLines();
        if (button == 0) {
            if (this.inside(mouseX, mouseY, this.sellButtonX(), this.sellTitleY(), SELL_BTN_W, SELL_BTN_H)) {
                if (this.hasSellItems()) {
                    WorkbenchNet.sendShopSell(ShopSellC2SPacket.ACTION_SELL, 0);
                }
                return true;
            }
            if (this.beginDrag(mouseX, mouseY, this.topPos + this.sellRowsTop(), this.sellTrackH(),
                    this.sellLines.size(), this.sellVisible, this.sellScroll, DRAG_SELL)) {
                return true;
            }
            return false;
        }
        if (button == 1) {
            int row = this.sellRowAt(mouseX, mouseY);
            if (row >= 0) {
                WorkbenchNet.sendShopSell(ShopSellC2SPacket.ACTION_REMOVE, this.sellLines.get(row));
                return true;
            }
        }
        return false;
    }

    /** 切换页签：重排背包槽，并把这一页各自的控件 / 滚动状态摆正。 */
    private boolean nativeTab() { return TeshinPages.isNativeTab(tab); }
    private boolean isBuyTab() { return isBuyTab(this.tab); }
    private boolean isBuyTab(int tab) {
        return tab == TeshinShopMenu.TAB_BUY || TeshinPages.shopId(tab) != null;
    }
    private boolean panelTab() { return tab == TeshinShopMenu.TAB_MOD || nativeTab(); }
    private boolean hasPanelModules() { return nativeTab() || !ClientWeaponModPanelModules.isEmpty(); }

    /** Called on the client main thread after the server selected the page. */
    public void pageChanged(TeshinShopMenu source) {
        if (source != menu) return;
        int tab = menu.activeTab();
        if (TeshinPages.isNativeTab(tab) && NativePanels.modules(menu.context().pageId()).isEmpty()) {
            minecraft.player.closeContainer();
            return;
        }
        if (this.tab == tab) {
            return;
        }
        int oldTab = this.tab;
        this.tab = tab;
        this.hoveredSlot = null;
        this.modStatsScroll = 0;
        // 每次切主标签都回到首个合法模块页（0）；菜单槽位随新的当前页解析结果重排。
        this.modModulePage = 0;
        this.layoutModPage();
        this.draggingScrollbar = DRAG_NONE;
        this.hoveredSellRow = -1;
        this.applyTabLayout();
        if (this.search != null) {
            this.search.setVisible(this.isBuyTab());
            if (!this.isBuyTab()) {
                // 离开购买页时释放搜索框焦点：否则隐藏后的输入框仍会在改装页吞掉数字键等按键
                this.search.setFocused(false);
            }
        }
        if (this.buyButton != null) {
            this.buyButton.visible = this.isBuyTab();
        }
        if (this.isBuyTab()) {
            this.commitQtyEdit();
            this.cart.clear();
            this.quantities.clear();
            this.cartScroll = 0;
            this.editingRow = -1;
            if (this.qtyEdit != null) this.qtyEdit.setVisible(false);
            this.refreshFilter();
        }
        if (tab == TeshinShopMenu.TAB_SELL) {
            WorkbenchNet.sendShopSell(ShopSellC2SPacket.ACTION_SYNC, 0);
            // 切走时可能正开着数量输入框，先提交再藏，避免它在另一页浮着
            this.commitQtyEdit();
            this.refreshSellLines();
            this.sellScroll = 0;
        }
        if (tab == TeshinShopMenu.TAB_UPGRADE) {
            // 强化页只看栏位里的东西：进来先按当前内容摆一次控件与目标等级
            this.commitQtyEdit();
            this.syncUpgradeState();
        }
        if (panelTab()) {
            // 改装页没有输入控件：切进来前先把购买页的数量编辑收下
            this.commitQtyEdit();
        }
        // 不在强化页时两个输入框一律藏掉，否则它们会在别的页继续吃按键
        this.applyUpgradeModeVisibility();
        // 切换与重排都完成后通知槽位面板模块（视图里的 tab 已是新页）
        if (TeshinPages.isNativeTab(oldTab) || TeshinPages.isNativeTab(tab) || hasPanelModules()) {
            ClientWeaponModPanelModules.onTabChanged(oldTab, tab, this.buildPanelView());
        }
    }

    /** 命中 tab 条：点哪个切哪个。 */
    private boolean handleTabClick(double mouseX, double mouseY) {
        double ry = mouseY - this.topPos - this.tabTop;
        if (ry < 0.0D || ry >= this.tabH) {
            return false;
        }
        for (int i = 0; i < tabCount; i++) {
            if (this.inside(mouseX, mouseY, this.tabX[i], this.tabTop, this.tabW[i], this.tabH)) {
                int target = tabAt(i);
                if (target == tab || !menu.ready()) return true;
                var id = TeshinPages.pageId(target);
                if (TeshinPages.tab(id) >= 0) {
                    var request = menu.request();
                    if (request != null) ModdingNet.select(new Select(request, id));
                } else if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, target);
                return true;
            }
        }
        return false;
    }

    // ── 强化页 ──

    /**
     * 控件行的横向排布（面板相对）。
     *
     * <p>绘制与命中区都调这几个方法，所以改一次两边一起变——售出页那套坐标方法也是同样的用意。</p>
     */
    /** 栏位的竖直中轴：控件、说明文字、按钮全部居中在这条线上。 */
    private int upgradeCenterX() {
        return this.upgradeX + UPGRADE_CELL / 2;
    }

    /** 「− 等级 ＋」这一组整体居中在栏位中轴。 */
    private int upgradeMinusX() {
        int cluster = STEP_BTN_W + 2 + UPGRADE_LEVEL_W + 2 + STEP_BTN_W;
        return this.upgradeCenterX() - cluster / 2;
    }

    private int upgradeLevelX() {
        return this.upgradeMinusX() + STEP_BTN_W + 2;
    }

    private int upgradePlusX() {
        return this.upgradeLevelX() + UPGRADE_LEVEL_W + 2;
    }

    /** 「升级 / 取出」按钮：居中在栏位中轴，落在说明行下面。 */
    private int upgradeButtonX() {
        return this.upgradeCenterX() - UPGRADE_BTN_W / 2;
    }

    /** ± 小按钮的顶部（在控件行里垂直居中）。 */
    private int upgradeStepY() {
        return this.upgradeRowY + (UPGRADE_ROW_H - STEP_BTN_W) / 2;
    }

    /** 输入框的顶部（同理，比控件行矮 2px 就上下各让 1px）。 */
    private int upgradeInputY() {
        return this.upgradeRowY + (UPGRADE_ROW_H - UPGRADE_INPUT_H) / 2;
    }

    /** 栏位里的物品：读菜单那份容器，客户端不需要再缓存一份（槽位同步会更新它）。 */
    private ItemStack upgradeStack() {
        return this.menu.upgradeStack();
    }

    /** 栏位状态：空 / 可升级改装件。判定顺序与服务端事务一致。 */
    private int upgradeMode() {
        ItemStack stack = this.upgradeStack();
        if (stack.isEmpty()) {
            return UPGRADE_MODE_NONE;
        }
        if (FusionUpgradeUtil.isDecomposable(stack)) {
            return UPGRADE_MODE_ITEM;
        }
        // 数据包 / 命令塞进来的非法物品：按空处理，不给它任何可点的控件
        return UPGRADE_MODE_NONE;
    }

    /** 强化页一帧的内容：标题、控件行、说明行、按钮与内融核心持有数。升级栏位本身由通用槽位循环画（WIDGET_Z）。 */
    private void renderUpgradePage(GuiGraphics guiGraphics) {
        // 以下所有元素都居中在「栏位竖直中轴」上，自上而下依次是：
        // 控件行 → 说明两行 → 按钮 → 内融核心持有数，读起来是一条竖线，不再左右各飘一块。
        int centerX = this.leftPos + this.upgradeCenterX();
        int rowY = this.topPos + this.upgradeRowY;
        int btnX = this.leftPos + this.upgradeButtonX();
        int btnY = this.topPos + this.upgradeBtnY;
        int mode = this.upgradeMode();

        if (mode == UPGRADE_MODE_ITEM) {
            FusionData data = FusionData.from(this.upgradeStack());
            int current = data.level();
            int max = data.maxLevel();
            int target = Mth.clamp(this.upgradeTarget, current, Math.max(current, max));

            // ± 在同一行：低于当前等级 / 高于上限时灰掉，视觉上先告诉玩家边界在哪
            int stepY = this.topPos + this.upgradeStepY();
            this.renderStepButton(guiGraphics, this.leftPos + this.upgradeMinusX(), stepY, false,
                    target > current);
            this.renderStepButton(guiGraphics, this.leftPos + this.upgradePlusX(), stepY, true,
                    target < max);

            int cost = this.upgradeCost();
            int infoY = this.topPos + this.upgradeInfoY;
            // 文案用显示等级（内部值 + 显示偏移）；费用/夹紧/发送仍走内部 0-based
            this.drawCentered(guiGraphics,
                    Component.translatable("xlvlib.shop.upgrade.level", data.displayLevel(), data.displayMaxLevel()),
                    centerX, infoY, COLOR_TEXT_DIM, true);
            // 池不够时消耗数字标红（§4.1）：这是玩家唯一能看出「为什么点不动」的地方
            boolean enough = this.menu.poolCount() >= cost;
            this.drawCentered(guiGraphics,
                    Component.translatable("xlvlib.shop.upgrade.cost", cost),
                    centerX, infoY + 11, enough ? COLOR_TEXT : COLOR_BAD, true);

            this.renderUpgradeButton(guiGraphics, btnX, btnY, this.canUpgrade());
        } else {
            // 空栏位（或不可能放进来的物品）：控件行的位置换成一句提示，按钮仍然画在下面但置灰，
            // 玩家能看出这一页正常状态下会有什么。
            this.drawCentered(guiGraphics, Component.translatable("xlvlib.shop.upgrade.empty"),
                    centerX, rowY + (UPGRADE_ROW_H - 8) / 2, COLOR_TEXT_DIM, true);
            this.renderUpgradeButton(guiGraphics, btnX, btnY, false);
        }
        // 内融核心持有数从底部池条挪到升级按钮正下方：出售页不再显示池条，底部 18px 腾给内容，
        // 固定面板高度因此可以从 258 降到 240。
        this.renderUpgradePool(guiGraphics, centerX, this.topPos + this.upgradePoolY());
    }

    /** 强化页「内融核心：N」的顶边（面板相对）：升级按钮底边向下留 {@link #UPGRADE_POOL_GAP}。 */
    private int upgradePoolY() {
        return this.upgradeBtnY + UPGRADE_BTN_H + UPGRADE_POOL_GAP;
    }

    /** 强化页的内融核心持有数：自绘菱形图标 + 文字，整体以升级按钮中轴居中，位于升级按钮正下方。 */
    private void renderUpgradePool(GuiGraphics guiGraphics, int centerX, int y) {
        Component pool = Component.translatable("xlvlib.shop.pool", this.menu.poolCount());
        int totalW = 20 + this.font.width(pool);
        int x = centerX - totalW / 2;
        // 内融核心已是纯数值、没有物品图标：这里自绘一枚金色菱形代替
        this.drawCoreIcon(guiGraphics, x, y);
        guiGraphics.drawString(this.font, pool, x + 20, y + 4, COLOR_TEXT, false);
    }

    /** 12×12 自绘小按钮：{@code plus} 决定画 ＋ 还是 −，配色沿用购买页步进器。 */
    private void renderStepButton(GuiGraphics guiGraphics, int x, int y, boolean plus, boolean enabled) {
        int foreground = enabled ? COLOR_TEXT : 0xFFA9B4BC;
        guiGraphics.fill(x, y, x + STEP_BTN_W, y + 12, COLOR_BUTTON);
        if (plus) {
            guiGraphics.fill(x + 5, y + 2, x + 7, y + 10, foreground);
            guiGraphics.fill(x + 2, y + 5, x + 10, y + 7, foreground);
        } else {
            guiGraphics.fill(x + 2, y + 5, x + 10, y + 7, foreground);
        }
    }

    /** 「升级」按钮：可用态金色描边，置灰时边框与文字一并变暗。 */
    private void renderUpgradeButton(GuiGraphics guiGraphics, int x, int y, boolean enabled) {
        boolean hovered = enabled && this.inside(this.frameMouseX, this.frameMouseY,
                this.upgradeButtonX(), this.upgradeBtnY, UPGRADE_BTN_W, UPGRADE_BTN_H);
        this.upgradeBtnHoverAnim = approach(this.upgradeBtnHoverAnim, hovered ? 1f : 0f);
        this.drawActionButton(guiGraphics, x, y, UPGRADE_BTN_W, UPGRADE_BTN_H, enabled,
                this.upgradeBtnHoverAnim, Component.translatable("xlvlib.shop.upgrade.button"));
    }

    /**
     * 每帧同步强化页状态：栏位物品换了就重置目标等级与输入框。
     *
     * <p>用 {@link ItemStack#matches} 比对<b>整份</b>快照（含 NBT）：升级成功后物品还是那件物品、
     * 只有等级 NBT 变了，也必须算「内容变了」，否则目标等级会停在旧值上、看起来像没升成功。</p>
     */
    private void syncUpgradeState() {
        ItemStack stack = this.upgradeStack();
        if (!ItemStack.matches(stack, this.upgradeSeen)) {
            this.upgradeSeen = stack.copy();
            this.upgradeTarget = FusionData.from(stack).level();
            if (this.upgradeLevelEdit != null) {
                // 内部目标值不变，输入框里填显示等级
                this.upgradeLevelEdit.setValue(Integer.toString(this.upgradeTarget + displayRankOffset()));
            }
        }
        this.applyUpgradeModeVisibility();
    }

    /** 按栏位内容决定是否显示等级输入框：只有可升级改装件模式才摆出来。 */
    private void applyUpgradeModeVisibility() {
        int mode = this.upgradeMode();
        boolean onPage = this.tab == TeshinShopMenu.TAB_UPGRADE;
        if (this.upgradeLevelEdit != null) {
            boolean show = onPage && mode == UPGRADE_MODE_ITEM;
            this.upgradeLevelEdit.setVisible(show);
            if (!show) {
                this.upgradeLevelEdit.setFocused(false);
            }
        }
    }

    /**
     * 把目标等级输入框摆到控件行上。
     *
     * <p>必须在 {@code super.init()} 之后调用（{@link #createWidgets()} 里）：布局只算面板相对坐标，
     * 而 {@code leftPos/topPos} 要等原版按 {@code imageWidth/Height} 居中之后才有效。</p>
     */
    private void positionUpgradeWidgets() {
        if (this.upgradeLevelEdit != null) {
            this.upgradeLevelEdit.setX(this.leftPos + this.upgradeLevelX());
            this.upgradeLevelEdit.setY(this.topPos + this.upgradeInputY());
        }
    }

    /** 目标等级的最小值 = 改装件当前等级（不能往下改，§4.1）。 */
    private int upgradeCurrentLevel() {
        return FusionData.from(this.upgradeStack()).level();
    }

    /** 目标等级的最大值 = 该改装件当前变体定义 JSON 的 maxLevel（0 表示没有等级系统）。 */
    private int upgradeMaxLevel() {
        return FusionData.from(this.upgradeStack()).maxLevel();
    }

    /**
     * 本次消耗 = {@code 升到目标等级的总价 − 当前等级的总价}，只调 {@link FusionUpgradeUtil}。
     *
     * <p>客户端算这个数只为了显示与按钮可用性，服务端会按同一个公式再算一遍，改包换不到便宜。</p>
     */
    private int upgradeCost() {
        ItemStack stack = this.upgradeStack();
        if (stack.isEmpty()) {
            return 0;
        }
        FusionData data = FusionData.from(stack);
        int target = Mth.clamp(this.upgradeTarget, data.level(), Math.max(data.level(), data.maxLevel()));
        return Math.max(0, FusionUpgradeUtil.getUpgradeCost(target, data)
                - FusionUpgradeUtil.getUpgradeCost(data.level(), data));
    }

    /** 「升级」按钮可点：目标高于当前等级、且池里够本次消耗。 */
    private boolean canUpgrade() {
        int current = this.upgradeCurrentLevel();
        return this.upgradeTarget > current
                && this.upgradeTarget <= this.upgradeMaxLevel()
                && this.menu.poolCount() >= this.upgradeCost();
    }

    /** 改目标等级：夹在 {@code [当前等级, 上限]} 里，并把文本同步回去（± 与输入框共用一个值）。 */
    private void setUpgradeTarget(int target) {
        FusionData data = FusionData.from(this.upgradeStack());
        int current = data.level();
        int clamped = Mth.clamp(target, current, Math.max(current, data.maxLevel()));
        this.upgradeTarget = clamped;
        if (this.upgradeLevelEdit != null) {
            // 内部存 0-based；回写文本时加显示偏移
            String text = Integer.toString(clamped + displayRankOffset());
            if (!text.equals(this.upgradeLevelEdit.getValue())) {
                this.upgradeLevelEdit.setValue(text);
            }
        }
    }

    /** 读输入框里的数字；空文本按 0，解析失败按 {@code fallback}。 */
    private static int parseUpgradeText(EditBox box, int fallback) {
        if (box == null) {
            return fallback;
        }
        String text = box.getValue();
        if (text == null || text.isEmpty()) {
            return 0;
        }
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException ignored) {
            // 过滤器只放数字，理论上到不了这里；真到了就当没输入，不抛异常
            return fallback;
        }
    }

    /** 失焦 / 回车时收下输入框里的数字，夹紧后回写文本（§7.4）。 */
    private void commitUpgradeInput() {
        if (this.upgradeMode() == UPGRADE_MODE_ITEM) {
            // 输入框里是显示等级：先按显示值解析，再减偏移换回内部 0-based 后夹紧
            int offset = displayRankOffset();
            int displayed = parseUpgradeText(this.upgradeLevelEdit, this.upgradeTarget + offset);
            this.setUpgradeTarget(displayed - offset);
        }
    }

    /** 强化页输入框是否正被聚焦（用于把按键优先转发给它）。 */
    private boolean upgradeInputFocused() {
        return this.upgradeLevelEdit != null && this.upgradeLevelEdit.isFocused();
    }

    /** 当前聚焦的那个强化页输入框。 */
    private EditBox focusedUpgradeBox() {
        if (this.upgradeLevelEdit != null && this.upgradeLevelEdit.isFocused()) {
            return this.upgradeLevelEdit;
        }
        return null;
    }

    /** 光标是否落在强化页某个输入框上（点击别处就先把输入收下）。 */
    private boolean insideUpgradeInputs(double mouseX, double mouseY) {
        return this.inside(mouseX, mouseY, this.upgradeLevelX(), this.upgradeInputY(),
                UPGRADE_LEVEL_W, UPGRADE_INPUT_H);
    }

    /**
     * 强化页的左键命中：± 、升级 / 取出按钮。
     *
     * <p>输入框本身不在这里处理——它是真实的 {@code EditBox} 控件，交给 {@code super.mouseClicked}
     * 去聚焦，否则光标和选区都不会工作。</p>
     */
    private boolean handleUpgradePageClick(double mouseX, double mouseY) {
        // 点按钮 / ± 之前先把输入框里的数字收下：玩家可能刚打完就点，不按回车。
        // 点在输入框自身上时不收——那一下要让原版去聚焦 / 定位光标，中途夹紧会打断输入。
        if (!this.insideUpgradeInputs(mouseX, mouseY)) {
            this.commitUpgradeInput();
        }
        int mode = this.upgradeMode();
        if (mode == UPGRADE_MODE_ITEM) {
            int stepY = this.upgradeStepY();
            if (this.inside(mouseX, mouseY, this.upgradeMinusX(), stepY, STEP_BTN_W, STEP_BTN_W)) {
                this.setUpgradeTarget(this.upgradeTarget - 1);
                return true;
            }
            if (this.inside(mouseX, mouseY, this.upgradePlusX(), stepY, STEP_BTN_W, STEP_BTN_W)) {
                this.setUpgradeTarget(this.upgradeTarget + 1);
                return true;
            }
        }
        if (this.inside(mouseX, mouseY, this.upgradeButtonX(), this.upgradeBtnY,
                UPGRADE_BTN_W, UPGRADE_BTN_H)) {
            this.sendUpgradeAction();
            return true;
        }
        return false;
    }

    /** 发强化页事务：目标等级先夹紧，服务端还会再算一遍（客户端数字只是期望值）。 */
    private void sendUpgradeAction() {
        if (this.upgradeMode() != UPGRADE_MODE_ITEM || !this.canUpgrade()) {
            return;
        }
        WorkbenchNet.sendShopUpgrade(ShopUpgradeC2SPacket.ACTION_UPGRADE, this.upgradeTarget);
    }

    private void renderRows(GuiGraphics guiGraphics) {
        int x0 = this.leftPos + this.listX;
        int y0 = this.topPos + this.listRowsTop();
        int content = this.contentLeft();
        int nameWidth = this.nameColW();

        // 商品区自己的表头，列轴与购物车完全一致
        int headerY = this.topPos + this.listY + 1;
        guiGraphics.drawString(this.font, Component.translatable("xlvlib.shop.col_name"), x0 + this.nameX(), headerY,
                COLOR_TEXT_DIM, false);
        this.drawCentered(guiGraphics, Component.translatable("xlvlib.shop.col_price"), x0 + this.unitCenterX(),
                headerY, COLOR_TEXT_DIM, false);
        this.drawCentered(guiGraphics, Component.translatable("xlvlib.shop.col_qty"), x0 + this.qtyCenterX(),
                headerY, COLOR_TEXT_DIM, false);
        this.drawCentered(guiGraphics, Component.translatable("xlvlib.shop.col_total"), x0 + this.totalCenterX(),
                headerY, COLOR_TEXT_DIM, false);
        guiGraphics.fill(x0, y0 - 1, x0 + this.rowW, y0, COLOR_ROW_LINE);
        for (int i = 0; i < this.visibleRows; i++) {
            int row = this.scroll + i;
            if (row >= this.filtered.size()) {
                break;
            }
            int index = this.filtered.get(row);
            ShopCatalogManager.Entry entry = this.entryAt(index);
            if (entry == null) {
                continue;
            }
            int rowY = y0 + i * this.rowH;
            boolean selected = this.cart.containsKey(index);
            int background = selected ? COLOR_ROW_SELECTED
                    : (row == this.hoveredRow ? COLOR_ROW_HOVER : COLOR_ROW);
            guiGraphics.fill(x0, rowY, x0 + this.rowW, rowY + this.rowH - 1, background);
            guiGraphics.fill(x0, rowY + this.rowH - 1, x0 + this.rowW, rowY + this.rowH, COLOR_ROW_LINE);

            // 勾选状态由整行底色表示（选中整行变蓝），不再额外画勾选框，把宽度让给名称
            int iconY = rowY + (this.rowH - 16) / 2;
            guiGraphics.renderItem(entry.stack(), x0 + content + 2, iconY);
        // 名称在行内垂直居中，并按名称列宽度截断，绝不会压到单价列
        guiGraphics.drawString(this.font, this.trim(entry.stack().getHoverName().getString(), nameWidth),
                x0 + this.nameX(), rowY + (this.rowH - 8) / 2, ShopDisplayRules.nameColor(entry.stack()), false);

            int count = this.quantityOf(index);
            this.renderStepper(guiGraphics, x0, rowY, count, selected);

            // 单价列：货币图标 + 价格，整体居中（数据包允许每条商品各用一种货币）
            this.drawPrice(guiGraphics, x0 + this.unitCenterX(), rowY, this.rowH,
                    entry.currency(), entry.price(), selected ? COLOR_PRICE : COLOR_TEXT_DIM);

            // 总计列：当前数量 × 单价（数量是记住的，勾选与否都不变）
            String subtotal = Integer.toString(count * entry.price());
            this.drawCentered(guiGraphics, Component.literal(subtotal), x0 + this.totalCenterX(),
                    rowY + (this.rowH - 8) / 2, selected ? COLOR_PRICE : COLOR_TEXT_DIM, true);
        }
    }

    private void renderStepper(GuiGraphics guiGraphics, int x0, int rowY, int count, boolean active) {
        int y = rowY + (this.rowH - 12) / 2;
        int foreground = active ? COLOR_TEXT : 0xFFA9B4BC;

        int minusX = x0 + this.minusX();
        guiGraphics.fill(minusX, y, minusX + STEP_BTN_W, y + 12, COLOR_BUTTON);
        guiGraphics.fill(minusX + 2, y + 5, minusX + 10, y + 7, foreground);

        int qtyX = x0 + this.qtyX();
        guiGraphics.fill(qtyX, y, qtyX + QTY_W, y + 12, COLOR_QTY_BG);
        String text = Integer.toString(count);
        guiGraphics.drawString(this.font, text, qtyX + (QTY_W - this.font.width(text)) / 2, y + 2,
                active ? COLOR_TEXT : COLOR_TEXT_DIM, false);

        int plusX = x0 + this.plusX();
        guiGraphics.fill(plusX, y, plusX + STEP_BTN_W, y + 12, COLOR_BUTTON);
        guiGraphics.fill(plusX + 5, y + 2, plusX + 7, y + 10, foreground);
        guiGraphics.fill(plusX + 2, y + 5, plusX + 10, y + 7, foreground);
    }

    // ── 滚动条：只有一套带参数的实现，商品列表 / 购物车 / 待售区共用 ──

    /** 商品列表滚动条（购买页）。 */
    private void renderScrollbar(GuiGraphics guiGraphics) {
        this.renderScrollbar(guiGraphics, this.topPos + this.listRowsTop(), this.listTrackH(),
                this.filtered.size(), this.visibleRows, this.scroll);
    }

    /**
     * 画一根竖向滚动条：轨道贴面板右缘内缩 6px 的同一条竖线，
     * 行数不超过可见行数时什么也不画。
     */
    private void renderScrollbar(GuiGraphics guiGraphics, int trackY, int trackH, int total, int visible,
                                 int scroll) {
        if (total <= visible) {
            return;
        }
        int trackX = this.leftPos + this.panelW - 6;
        guiGraphics.fill(trackX, trackY, trackX + 4, trackY + trackH, COLOR_SCROLL_TRACK);
        int[] thumb = this.scrollThumb(trackY, trackH, total, visible, scroll);
        if (thumb != null) {
            guiGraphics.fill(trackX, thumb[0], trackX + 4, thumb[0] + thumb[1], COLOR_SCROLL_THUMB);
        }
    }

    /** 滚动条拇指的 {顶部 Y, 高度}（屏幕坐标）；不需要滚动时返回 null。 */
    private int[] scrollThumb(int trackY, int trackH, int total, int visible, int scroll) {
        int maxScroll = Math.max(0, total - visible);
        if (maxScroll <= 0) {
            return null;
        }
        int height = Math.max(8, (int) ((long) trackH * visible / Math.max(visible, total)));
        int y = trackY + (int) ((long) (trackH - height) * scroll / maxScroll);
        return new int[]{y, height};
    }

    /** 商品列表里实际画出来的行数（数据不足时少于可见行数）。 */
    private int listRowsDrawn() {
        return Math.max(1, Math.min(this.visibleRows, Math.max(1, this.filtered.size())));
    }

    /** 购物车里实际画出来的行数。 */
    private int cartRowsDrawn() {
        return Math.max(1, Math.min(this.cartVisible, Math.max(1, this.cart.size())));
    }

    /**
     * 商品列表滚动条的轨道高度：首行顶边到末行填充的底边。
     * 末行最后 1px 是与下一行之间的分隔线，不算行本身，所以再减掉 1px，
     * 否则轨道会比最后一格多出那一像素，看着「长了一点」。
     */
    private int listTrackH() {
        return Math.max(1, this.listRowsDrawn() * this.rowH - 1);
    }

    /** 购物车滚动条的轨道高度：同理，减掉末行分隔线那 1px。 */
    private int cartTrackH() {
        return Math.max(1, this.cartRowsDrawn() * this.cartRowH - 1);
    }

    /** 购物车明细区（屏幕坐标）的顶部 Y，和商品列表一样从区域起点开始画轨道。 */
    private int cartRowsTopY() {
        return this.topPos + this.topOfCartRows();
    }

    private void renderCartScrollbar(GuiGraphics guiGraphics) {
        // 轨道 X 与商品列表滚动条使用同一条竖线（面板右边缘内缩 6px），
        // 否则购物车轨道会因 cartX 的留白而整体左移，两根条看起来不在一条线上
        this.renderScrollbar(guiGraphics, this.cartRowsTopY(), this.cartTrackH(),
                this.cart.size(), this.cartVisible, this.cartScroll);
    }

    /** 待售区滚动条（出售页）。 */
    private void renderSellScrollbar(GuiGraphics guiGraphics) {
        this.renderScrollbar(guiGraphics, this.topPos + this.sellRowsTop(), this.sellTrackH(),
                this.sellLines.size(), this.sellVisible, this.sellScroll);
    }

    /**
     * 按下滚动条就进入拖拽：按在拇指上保留抓取偏移，按在空白轨道上直接跳到该位置。
     *
     * @return 命中滚动条返回 true
     */
    private boolean beginScrollbarDrag(double mouseX, double mouseY) {
        if (this.beginDrag(mouseX, mouseY, this.topPos + this.listRowsTop(), this.listTrackH(),
                this.filtered.size(), this.visibleRows, this.scroll, DRAG_LIST)) {
            return true;
        }
        return this.beginDrag(mouseX, mouseY, this.cartRowsTopY(), this.cartTrackH(),
                this.cart.size(), this.cartVisible, this.cartScroll, DRAG_CART);
    }

    /**
     * 滚动条的通用命中与拖拽入口。
     *
     * <p>按下时把这一根条的几何记进 {@code drag*} 字段，之后 {@link #dragScrollTo(double)} 只按记录换算，
     * 三种列表共用同一份逻辑，不会各自长出第二份拇指算法。</p>
     */
    private boolean beginDrag(double mouseX, double mouseY, int trackY, int trackH, int total, int visible,
                              int scroll, int kind) {
        int trackX = this.leftPos + this.panelW - 4;
        int[] thumb = this.scrollThumb(trackY, trackH, total, visible, scroll);
        if (thumb == null
                || mouseX < trackX - SCROLL_HIT_W / 2
                || mouseX >= trackX + 4 + SCROLL_HIT_W / 2
                || mouseY < trackY
                || mouseY >= trackY + trackH) {
            return false;
        }
        boolean onThumb = mouseY >= thumb[0] && mouseY < thumb[0] + thumb[1];
        this.dragGrabOffset = onThumb ? mouseY - thumb[0] : thumb[1] / 2.0D;
        this.draggingScrollbar = kind;
        this.dragTrackY = trackY;
        this.dragTrackH = trackH;
        this.dragTotal = total;
        this.dragVisible = visible;
        this.dragScrollTo(mouseY);
        return true;
    }

    /**
     * 改装页左侧属性列表的滚动条拖拽入口。
     * 几何与 {@link #renderModStats} 绘制时完全一致：轨道从正文首行顶到面板底部内边距，宽度 2px；
     * 命中向左右各放宽 6px 便于点中。按下后同样把几何写入 {@code drag*} 字段，拖动复用 {@link #dragScrollTo}。
     */
    private boolean beginModStatsDrag(double mouseX, double mouseY) {
        if (!panelTab()) {
            return false;
        }
        int visible = Math.max(0, (this.modStatsH - MOD_STATS_ROWS_TOP) / MOD_STATS_LINE_H);
        if (visible <= 0) {
            return false;
        }
        int total = this.panelStatRows().size();
        int trackY = this.topPos + this.modStatsY + MOD_STATS_ROWS_TOP;
        int trackH = Math.max(1, this.modStatsH - MOD_STATS_ROWS_TOP);
        int[] thumb = this.scrollThumb(trackY, trackH, total, visible, this.modStatsScroll);
        if (thumb == null) {
            return false;
        }
        int trackX = this.leftPos + this.modStatsX + this.modStatsW - 1;
        int hitPad = 6;
        if (mouseX < trackX - hitPad || mouseX >= trackX + 2 + hitPad
                || mouseY < trackY || mouseY >= trackY + trackH) {
            return false;
        }
        boolean onThumb = mouseY >= thumb[0] && mouseY < thumb[0] + thumb[1];
        // 按在拇指上保留抓取偏移，按在空白轨道上让拇指中心跳到光标处
        this.dragGrabOffset = onThumb ? mouseY - thumb[0] : thumb[1] / 2.0D;
        this.draggingScrollbar = DRAG_MOD_STATS;
        this.dragTrackY = trackY;
        this.dragTrackH = trackH;
        this.dragTotal = total;
        this.dragVisible = visible;
        this.dragScrollTo(mouseY);
        return true;
    }

    /** 某种滚动条对应的滚动量字段。 */
    private int scrollOf(int kind) {
        return switch (kind) {
            case DRAG_CART -> this.cartScroll;
            case DRAG_SELL -> this.sellScroll;
            case DRAG_MOD_STATS -> this.modStatsScroll;
            default -> this.scroll;
        };
    }

    private void setScroll(int kind, int value) {
        switch (kind) {
            case DRAG_CART -> this.cartScroll = value;
            case DRAG_SELL -> this.sellScroll = value;
            case DRAG_MOD_STATS -> this.modStatsScroll = value;
            default -> this.scroll = value;
        }
    }

    /** 拖拽中：把光标位置换算成滚动位置。 */
    private void dragScrollTo(double mouseY) {
        if (this.draggingScrollbar == DRAG_NONE) {
            return;
        }
        int[] thumb = this.scrollThumb(this.dragTrackY, this.dragTrackH, this.dragTotal, this.dragVisible,
                this.scrollOf(this.draggingScrollbar));
        if (thumb == null) {
            return;
        }
        int travel = this.dragTrackH - thumb[1];
        double ratio = travel <= 0 ? 0.0D
                : (mouseY - this.dragGrabOffset - this.dragTrackY) / travel;
        int maxScroll = Math.max(0, this.dragTotal - this.dragVisible);
        this.setScroll(this.draggingScrollbar, Mth.clamp((int) Math.round(ratio * maxScroll), 0, maxScroll));
    }

    /** 购物车明细区的顶部（相对 cartY）：标题下面那条表头之后。 */
    private int topOfCartRows() {
        return this.cartY + CART_TITLE_H + CART_HEADER_H;
    }

    /** 购物车数量列 / 总计列的宽度（表头文字比数字宽，按表头给）。 */
    private static final int CART_QTY_COL_W = 26;
    private static final int CART_TOTAL_COL_W = 34;
    /** 名称列与数量列之间的固定间隔。 */
    private static final int CART_COL_GAP = 8;

    private void renderCart(GuiGraphics guiGraphics) {
        int x0 = this.leftPos + this.cartX;
        int y0 = this.topPos + this.cartY;
        int rowsTop = this.topPos + this.topOfCartRows();
        int rowsBottom = y0 + this.cartH - CART_FOOTER_H;

        // 标题行与表头行不铺自己的底色，直接露面板底色
        guiGraphics.fill(x0, y0, x0 + this.cartW, y0 + 1, COLOR_ROW_LINE);
        guiGraphics.fill(x0, rowsTop - 1, x0 + this.cartW, rowsTop, COLOR_ROW_LINE);
        guiGraphics.fill(x0, rowsBottom, x0 + this.cartW, rowsBottom + 1, COLOR_ROW_LINE);

        guiGraphics.drawString(this.font, Component.translatable("xlvlib.shop.preview"), x0 + 4, y0 + 4,
                COLOR_PRICE, false);

        List<Map.Entry<Integer, Integer>> lines = new ArrayList<>(this.cart.entrySet());
        this.cartScroll = Mth.clamp(this.cartScroll, 0, Math.max(0, lines.size() - this.cartVisible));

        // 四列，横向基准直接沿用商品列表那一套：名称列同一个起点同一个宽度，
        // 单价 / 数量 / 总计各自对准列表对应列的中心轴
        int nameLeft = this.nameX();
        int nameW = this.tableNameW();
        int unitCenter = this.unitCenterX();
        int qtyCenter = this.qtyCenterX();
        int totalCenter = this.totalCenterX();

        int headerY = y0 + CART_TITLE_H + 1;
        guiGraphics.drawString(this.font, Component.translatable("xlvlib.shop.col_name"), x0 + nameLeft, headerY,
                COLOR_TEXT_DIM, false);
        this.drawCentered(guiGraphics, Component.translatable("xlvlib.shop.col_price"), x0 + unitCenter, headerY,
                COLOR_TEXT_DIM, false);
        this.drawCentered(guiGraphics, Component.translatable("xlvlib.shop.col_qty"), x0 + qtyCenter, headerY,
                COLOR_TEXT_DIM, false);
        this.drawCentered(guiGraphics, Component.translatable("xlvlib.shop.col_total"), x0 + totalCenter, headerY,
                COLOR_TEXT_DIM, false);

        for (int i = 0; i < this.cartVisible && this.cartScroll + i < lines.size(); i++) {
            Map.Entry<Integer, Integer> line = lines.get(this.cartScroll + i);
            ShopCatalogManager.Entry entry = this.entryAt(line.getKey());
            if (entry == null) {
                continue;
            }
            int y = rowsTop + i * this.cartRowH;
            // 每条明细自己一块行底色，行与行之间留 1px 露出面板底色；
            // 行宽与商品列表的行完全一致（同一个 x0、同一个 rowW）
            guiGraphics.fill(x0, y, x0 + this.cartW, y + this.cartRowH - 1, COLOR_ROW);
            guiGraphics.fill(x0, y + this.cartRowH - 1, x0 + this.cartW, y + this.cartRowH, COLOR_ROW_LINE);

            int subtotal = entry.price() * line.getValue();
            int iconY = y + (this.cartRowH - 16) / 2;
            int textY = y + (this.cartRowH - 8) / 2;
            guiGraphics.renderItem(entry.stack(), x0 + nameLeft - 20, iconY);
        guiGraphics.drawString(this.font,
                this.trim(entry.stack().getHoverName().getString(), nameW), x0 + nameLeft, textY,
                ShopDisplayRules.nameColor(entry.stack()), false);
            // 单价列同样带货币图标
            this.drawPrice(guiGraphics, x0 + unitCenter, y, this.cartRowH,
                    entry.currency(), entry.price(), COLOR_TEXT);
            this.drawCentered(guiGraphics, Component.literal(Integer.toString(line.getValue())),
                    x0 + qtyCenter, textY, COLOR_TEXT, true);
            this.drawCentered(guiGraphics, Component.literal(Integer.toString(subtotal)),
                    x0 + totalCenter, textY, COLOR_PRICE, true);
        }
    }

    /**
     * 以 centerX 为竖轴居中画一段文字。
     * 浅象牙底上投影字的深色偏移副本会读作「虚影/重影」：这里忽略 shadow 参数、强制无投影。
     */
    private void drawCentered(GuiGraphics guiGraphics, Component text, int centerX, int y, int color,
                              boolean shadow) {
        guiGraphics.drawString(this.font, text, centerX - this.font.width(text) / 2, y, color, false);
    }

    /**
     * 给 EditBox 用的「无投影」字体包装：原版 EditBox.renderWidget 内部硬编码
     * {@code drawString(font, ..., color)}（5 参重载默认带投影），浅底上同样出虚影。
     * 这里子类化 Font、把全部 drawInBatch 重载的 dropShadow 强制 false ——
     * 字形源（FontSet 函数）从原字体按<b>类型</b>反射取出（不依赖字段名，生产 SRG 环境同样可用），
     * 宽度/截断/光标等度量与原字体完全一致，vanilla 输入框逻辑一行不动。
     * 反射不可用时回退原字体（保留投影，不影响功能）。
     */
    private static Font shadowlessFont(Font donor) {
        try {
            Field glyphSourceField = null;
            for (Field f : Font.class.getDeclaredFields()) {
                if (f.getType() == Function.class) {
                    glyphSourceField = f;
                    break;
                }
            }
            if (glyphSourceField == null) {
                return donor;
            }
            glyphSourceField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Function<ResourceLocation, FontSet> glyphSource =
                    (Function<ResourceLocation, FontSet>) glyphSourceField.get(donor);
            return new Font(glyphSource, false) {
                @Override
                public int drawInBatch(String text, float x, float y, int color, boolean dropShadow,
                                       Matrix4f pose, MultiBufferSource buffer, Font.DisplayMode mode,
                                       int backgroundColor, int packedLight) {
                    return super.drawInBatch(text, x, y, color, false, pose, buffer, mode, backgroundColor, packedLight);
                }

                @Override
                public int drawInBatch(String text, float x, float y, int color, boolean dropShadow,
                                       Matrix4f pose, MultiBufferSource buffer, Font.DisplayMode mode,
                                       int backgroundColor, int packedLight, boolean bidirectional) {
                    return super.drawInBatch(text, x, y, color, false, pose, buffer, mode, backgroundColor, packedLight, bidirectional);
                }

                @Override
                public int drawInBatch(Component text, float x, float y, int color, boolean dropShadow,
                                       Matrix4f pose, MultiBufferSource buffer, Font.DisplayMode mode,
                                       int backgroundColor, int packedLight) {
                    return super.drawInBatch(text, x, y, color, false, pose, buffer, mode, backgroundColor, packedLight);
                }

                @Override
                public int drawInBatch(FormattedCharSequence text, float x, float y, int color, boolean dropShadow,
                                       Matrix4f pose, MultiBufferSource buffer, Font.DisplayMode mode,
                                       int backgroundColor, int packedLight) {
                    return super.drawInBatch(text, x, y, color, false, pose, buffer, mode, backgroundColor, packedLight);
                }
            };
        } catch (ReflectiveOperationException | RuntimeException e) {
            return donor;
        }
    }

    /** 仅在多页且命中内置模块上方的 < / > 时显示上一页/下一页与边界循环提示。 */
    private boolean renderModPageArrowTooltip(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        WeaponModPanelPages pages = this.modPanelPages;
        if (!panelTab() || pages == null || pages.pageCount() <= 1) {
            return false;
        }
        boolean prev = this.inside(mouseX, mouseY, this.modPagePrevX(), this.modPageButtonY(), MOD_PAGE_BTN_W, MOD_PAGE_BTN_H);
        boolean next = this.inside(mouseX, mouseY, this.modPageNextX(), this.modPageButtonY(), MOD_PAGE_BTN_W, MOD_PAGE_BTN_H);
        if (!prev && !next) {
            return false;
        }
        String key = prev ? "xlvlib.shop.mod.page_prev" : "xlvlib.shop.mod.page_next";
        List<Component> tips = List.of(Component.translatable(key),
                Component.translatable(key + ".tip").withStyle(ChatFormatting.GRAY));
        guiGraphics.flush();
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0.0D, 0.0D, TOOLTIP_Z);
        guiGraphics.renderTooltip(this.font, tips, Optional.empty(), mouseX, mouseY);
        guiGraphics.flush();
        guiGraphics.pose().popPose();
        return true;
    }

    private void renderHoverTooltip(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        if (this.tab == TeshinShopMenu.TAB_SELL) {
            this.renderSellTooltip(guiGraphics, mouseX, mouseY);
            return;
        }
        if (this.tab == TeshinShopMenu.TAB_UPGRADE) {
            this.renderUpgradeSlotTooltip(guiGraphics, mouseX, mouseY);
            return;
        }
        if (panelTab()) {
            if (!this.renderModPageArrowTooltip(guiGraphics, mouseX, mouseY)) {
                this.renderModTooltip(guiGraphics, mouseX, mouseY);
            }
            return;
        }
        if (this.hoveredRow < 0 || this.hoveredRow >= this.filtered.size()) {
            return;
        }
        // 只有鼠标落在左侧「图标 + 名称」这一块时才弹提示；
        // 单价列、步进器、价格区都不弹，避免整行都能弹出提示遮挡视线
        double rx = mouseX - (this.leftPos + this.listX);
        if (rx < 0.0D || rx >= this.nameX() + this.nameColW()) {
            return;
        }
        ShopCatalogManager.Entry entry = this.entryAt(this.filtered.get(this.hoveredRow));
        if (entry == null) {
            return;
        }
        ItemStack stack = entry.stack();
        // 用原版容器界面同一条取 tooltip 的路径（会触发 Forge 的物品 tooltip 事件，
        // 改装件栏位/等级/效果这些由前置模组补的行才会有）；渲染时必须把真实 ItemStack
        // 一起传入，否则 GatherComponents 拿到空栈，极性图标/限宽等客户端组件会丢失。
        guiGraphics.flush();
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0.0D, 0.0D, TOOLTIP_Z);
        guiGraphics.renderTooltip(this.font, getTooltipFromItem(this.minecraft, stack),
                Optional.empty(), stack, mouseX, mouseY);
        guiGraphics.flush();
        guiGraphics.pose().popPose();
    }

    /**
     * 出售页悬停待售行：走和购买页同一条 {@code getTooltipFromItem} 路径（会触发 Forge 的物品 tooltip 事件），
     * 末尾追加一行「可换取 N 内融核心」，省得玩家自己按公式算。
     */
    private void renderSellTooltip(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        if (this.hoveredSellRow < 0 || this.hoveredSellRow >= this.sellLines.size()) {
            return;
        }
        ItemStack stack = this.sellStack(this.sellLines.get(this.hoveredSellRow));
        if (stack.isEmpty()) {
            return;
        }
        List<Component> lines = new ArrayList<>(getTooltipFromItem(this.minecraft, stack));
        // 卡牌已由 ModdingItemTooltipHandler 统一追加出售价行；这里只为非卡牌的容器补一行。
        if (!com.xlxyvergil.xlvlib.modding.ModCardItem.isCard(stack)) {
            lines.add(Component.translatable("xlvlib.shop.sell.value", FusionUpgradeUtil.sellValue(stack)));
        }
        guiGraphics.flush();
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0.0D, 0.0D, TOOLTIP_Z);
        guiGraphics.renderTooltip(this.font, lines, Optional.empty(), stack, mouseX, mouseY);
        guiGraphics.flush();
        guiGraphics.pose().popPose();
    }

    /**
     * 强化页：悬停升级栏位时的完整 tooltip。
     *
     * <p>和出售页一样走 {@code getTooltipFromItem}（会触发 Forge 的物品 tooltip 事件，
     * 改装件的等级 / 栏位 / 效果这些由前置模组补的行才会出现）；内融容器再补一行当前核心数，
     * 因为「这个容器里还剩多少」是决定它值多少钱的关键信息。</p>
     */
    private void renderUpgradeSlotTooltip(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        Slot hovered = this.hoveredSlot;
        if (hovered == null || !hovered.hasItem()) {
            return;
        }
        ItemStack stack = hovered.getItem();
        List<Component> lines = new ArrayList<>(getTooltipFromItem(this.minecraft, stack));
        if (stack.getItem() instanceof FusionVesselItem) {
            lines.add(Component.translatable("item.xlvlib.fusion_vessel.count",
                            FusionVesselItem.getFusionCount(stack), FusionVesselItem.getCapacity())
                    .withStyle(ChatFormatting.GOLD));
        }
        guiGraphics.flush();
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0.0D, 0.0D, TOOLTIP_Z);
        guiGraphics.renderTooltip(this.font, lines, Optional.empty(), stack, mouseX, mouseY);
        guiGraphics.flush();
        guiGraphics.pose().popPose();
    }

    /**
     * 改装页悬停提示：有物品的槽位只显示物品自身 tooltip，不额外列出已安装/未安装的改装件名称。
     * 改装位里的改装件会触发 {@code WeaponModTooltipHandler} 的等级/稀有度/限定/效果行。
     * 空的特殊槽/赋能槽显示槽位名称提示，方便区分右侧两格；其余空槽不弹提示。
     */
    /** 菜单下标 → 所属改装槽组（仅改装位区间；其它槽返回 null）。 */
    private WeaponModSlotGroup groupForSlot(int menuIndex) {
        if (nativeTab()) return null;
        int ordinal = menuIndex - (menu.hostIndex() + 1);
        return ordinal < 0 ? null : WeaponModSlots.groupOfOrdinal(ordinal);
    }

    private void renderModTooltip(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        Slot hovered = this.hoveredSlot;
        if (hovered == null) {
            return;
        }
        List<Component> lines = null;
        if (!hovered.hasItem() && nativeTab()) {
            int ordinal = hovered.index - menu.hostIndex() - 1;
            var page = TeshinPages.nativePage(menu.context().pageId());
            if (ordinal < 0 || ordinal >= page.slots().size()) return;
            lines = List.of(Component.translatable(page.slots().get(ordinal).translationKey()));
        } else if (!hovered.hasItem()) {
            WeaponModSlotGroup group = groupForSlot(hovered.index);
            if (group == null || group.nameKey() == null || group.nameKey().isEmpty()) {
                return;
            }
            lines = group.descriptionKey() == null || group.descriptionKey().isEmpty()
                    ? List.of(Component.translatable(group.nameKey()))
                    : List.of(Component.translatable(group.nameKey()),
                            Component.translatable(group.descriptionKey()).withStyle(ChatFormatting.GRAY));
        }
        guiGraphics.flush();
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0.0D, 0.0D, TOOLTIP_Z);
        if (hovered.hasItem()) {
            // 已装卡走原版 ItemStack tooltip 管线：保留 GatherComponents、自定义 ClientTooltipComponent 图标与颜色。
            // 旧实现把物品行烘成纯 Component 再画，改装页内会丢失极性图标等客户端组件。
            guiGraphics.renderTooltip(this.font, hovered.getItem(), mouseX, mouseY);
        } else {
            guiGraphics.renderTooltip(this.font, lines, Optional.empty(), mouseX, mouseY);
        }
        guiGraphics.flush();
        guiGraphics.pose().popPose();
    }

    private void nativeClick(Slot slot, Operation op, int hotbar) {
        if (slot == null || slot.x < 0 || !slot.isActive()) return;
        int id = slot.index, host = menu.hostIndex();
        Endpoint end = id < 36 ? Endpoint.INVENTORY : id == host ? Endpoint.HOST : Endpoint.INSTALLED;
        int index = end == Endpoint.INVENTORY ? id : end == Endpoint.HOST ? 0 : id - host - 1;
        if (index < 0) return;
        var request = menu.request();
        if (request != null) ModdingNet.exchange(new Exchange(request, menu.getStateId(), op, end, index, hotbar));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!this.canvasFitsFixedPanel()) {
            return false;
        }
        // 注意：1.20.1 的 AbstractContainerScreen.mouseClicked 末尾无条件 return true，
        // 所以必须先处理自己画的行控件，再交给 super（否则 super 会把点击全部吞掉）。
        if (this.editingRow >= 0 && !this.insideQtyBox(mouseX, mouseY)) {
            this.commitQtyEdit();
        }
        // tab 条在面板最顶上，优先于任何行区命中
        if (button == 0 && this.handleTabClick(mouseX, mouseY)) {
            return true;
        }
        // 改装页槽位面板模块：排在页签之后、模块页箭头/属性栏拖拽/原版槽位点击之前；返回 true 直接消费。
        // 分页解析只激活当前页模块，分发器只把事件交给激活模块（L20 还保留模态/可见区域判断）。
        if (panelTab() && hasPanelModules()
                && this.modPanelResolution != null
                && ClientWeaponModPanelModules.mouseClicked(mouseX, mouseY, button, this.buildPanelView())) {
            return true;
        }
        // 强化页：点到别处就先把输入框里的数字收下（原版 EditBox 不会因为点别处自动失焦）
        if (this.upgradeInputFocused() && !this.insideUpgradeInputs(mouseX, mouseY)) {
            this.commitUpgradeInput();
        }
        if (this.tab == TeshinShopMenu.TAB_UPGRADE) {
            if (button == 0 && this.handleUpgradePageClick(mouseX, mouseY)) {
                return true;
            }
            // 其余点击（背包槽、升级栏位、输入框）都交给原版：升级栏位是真实暂存槽
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (panelTab()) {
            // 右上角 < / >：按模块 order 循环切页；排在模块模态点击之后，弹层打开时不会绕过它切页。
            if (this.handleModPageArrowClick(mouseX, mouseY, button)) {
                return true;
            }
            if (nativeTab()) {
                if (button == 0) for (Slot slot : menu.slots) {
                    if (slot.x < 0 || !slot.isActive() || !isHovering(slot.x, slot.y, 16, 16, mouseX, mouseY)) continue;
                    nativeClick(slot, hasShiftDown() ? Operation.SHIFT : Operation.PICK, -1);
                    break;
                }
                return true;
            }
            // 属性栏滚动条：左键按下拇指或轨道即进入拖拽，后续移动/松开由通用 mouseDragged/mouseReleased 接管
            if (button == 0 && this.beginModStatsDrag(mouseX, mouseY)) {
                return true;
            }
            // 页签点击已由前面的 handleTabClick 处理；其余点击（槽位/背包）全部交给原版
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (this.tab == TeshinShopMenu.TAB_SELL) {
            if (this.handleSellPageClick(mouseX, mouseY, button)) {
                return true;
            }
            // 背包槽的点击交给 super：右键由 slotClicked 转成「放进待售区」，
            // 左键在 slotClicked 里被明确忽略（不走原版拾取，见那边的说明）。
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (button == 0 && this.beginScrollbarDrag(mouseX, mouseY)) {
            return true;
        }
        if (button == 0 && this.handleListClick(mouseX, mouseY)) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (!this.canvasFitsFixedPanel()) {
            return false;
        }
        if (this.draggingScrollbar != DRAG_NONE) {
            this.dragScrollTo(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (!this.canvasFitsFixedPanel()) {
            return false;
        }
        if (panelTab() && hasPanelModules()
                && this.modPanelResolution != null
                && ClientWeaponModPanelModules.mouseReleased(mouseX, mouseY, button, this.buildPanelView())) {
            return true;
        }
        if (this.draggingScrollbar != DRAG_NONE) {
            this.draggingScrollbar = DRAG_NONE;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private boolean insideQtyBox(double mouseX, double mouseY) {
        if (this.editingRow < 0 || this.editingRow >= this.filtered.size()) {
            return false;
        }
        int y = this.listRowsTop() + (this.editingRow - this.scroll) * this.rowH + (this.rowH - 12) / 2;
        return this.inside(mouseX, mouseY, this.listX + this.qtyX(), y, QTY_W, 12);
    }

    /** 把某一行的数量格子变成输入框，输入的数字就是购买数量。 */
    private void beginQtyEdit(int row) {
        this.commitQtyEdit();
        int index = this.filtered.get(row);
        int y = this.listRowsTop() + (row - this.scroll) * this.rowH + (this.rowH - 12) / 2;
        this.editingRow = row;
        this.qtyEdit.setX(this.leftPos + this.listX + this.qtyX());
        this.qtyEdit.setY(this.topPos + y);
        this.qtyEdit.setValue(Integer.toString(this.quantityOf(index)));
        this.qtyEdit.setVisible(true);
        this.qtyEdit.setFocused(true);
        this.setFocused(this.qtyEdit);
    }

    /** 收下输入框里的数字：0 或空表示取消勾选，超过上限按上限算。数量本身会记住。 */
    private void commitQtyEdit() {
        if (this.editingRow < 0) {
            return;
        }
        if (this.editingRow < this.filtered.size()) {
            int index = this.filtered.get(this.editingRow);
            String text = this.qtyEdit.getValue();
            int count;
            try {
                count = text.isEmpty() ? 0 : Integer.parseInt(text);
            } catch (NumberFormatException ignored) {
                count = 0;
            }
            if (count <= 0) {
                this.cart.remove(index);
                this.quantities.put(index, 1);
            } else {
                this.setQuantity(index, count);
            }
            this.cartScroll = Mth.clamp(this.cartScroll, 0, Math.max(0, this.cart.size() - this.cartVisible));
        }
        this.hideQtyEdit();
    }

    private void hideQtyEdit() {
        this.editingRow = -1;
        if (this.qtyEdit != null) {
            this.qtyEdit.setVisible(false);
            this.qtyEdit.setFocused(false);
        }
    }

    /** 处理行内的勾选框 / 数量格 / 减号 / 加号；命中返回 true。 */
    private boolean handleListClick(double mouseX, double mouseY) {
        int row = this.rowAt(mouseX, mouseY);
        if (row < 0) {
            return false;
        }
        int index = this.filtered.get(row);
        double rx = mouseX - (this.leftPos + this.listX);
        double ry = mouseY - (this.topPos + this.listRowsTop() + (row - this.scroll) * this.rowH);
        // 整块「− 数量 ＋」都是交互区：点在这块里的空隙上什么也不做，但绝不切换勾选
        int stepLeft = this.minusX();
        int stepRight = this.plusX() + STEP_BTN_W;
        if (rx >= stepLeft && rx < stepRight) {
            int bandY = (this.rowH - 12) / 2;
            boolean onBand = ry >= bandY && ry < bandY + 12;
            if (onBand) {
                if (rx >= this.qtyX() && rx < this.qtyX() + QTY_W) {
                    this.beginQtyEdit(row);
                } else if (rx < this.qtyX()) {
                    this.step(index, -1);
                } else {
                    this.step(index, 1);
                }
            }
            return true;
        }
        if (rx >= 0 && rx < this.rowW && ry >= 0 && ry < this.rowH) {
            this.toggle(index);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        if (!this.canvasFitsFixedPanel()) {
            return false;
        }
        if (panelTab() && hasPanelModules()
                && this.modPanelResolution != null
                && ClientWeaponModPanelModules.mouseScrolled(mouseX, mouseY, scrollY, this.buildPanelView())) {
            return true;
        }
        this.commitQtyEdit();
        // 强化页没有可滚动的列表：滚轮不该去滚购买页那两张表（它们在这一页不可见）
        if (this.tab == TeshinShopMenu.TAB_UPGRADE) {
            return super.mouseScrolled(mouseX, mouseY, scrollY);
        }
        if (panelTab()) {
            // 模块区不再滚动（每模块独占一页，页内完整容纳）；只保留左侧属性栏的独立滚动。
            if (nativeTab() && !this.inside(mouseX, mouseY, this.modStatsX, this.modStatsY, this.modStatsW + 5, this.modStatsH)) {
                return true;
            }
            if (this.inside(mouseX, mouseY, this.modStatsX, this.modStatsY, this.modStatsW + 5, this.modStatsH)) {
                int rows = Math.max(0, (this.modStatsH - MOD_STATS_ROWS_TOP) / MOD_STATS_LINE_H);
                int maxScroll = rows <= 0 ? 0
                        : Math.max(0, this.panelStatRows().size() - rows);
                this.modStatsScroll = Mth.clamp(this.modStatsScroll - (int) Math.signum(scrollY), 0, maxScroll);
                return true;
            }
            return super.mouseScrolled(mouseX, mouseY, scrollY);
        }
        if (this.tab == TeshinShopMenu.TAB_SELL) {
            if (this.inside(mouseX, mouseY, this.listX, this.sellRowsTop(), this.rowW,
                    this.sellVisible * this.sellRowH)) {
                this.refreshSellLines();
                this.sellScroll = Mth.clamp(this.sellScroll - (int) Math.signum(scrollY), 0,
                        Math.max(0, this.sellLines.size() - this.sellVisible));
                return true;
            }
            return super.mouseScrolled(mouseX, mouseY, scrollY);
        }
        if (this.inside(mouseX, mouseY, this.listX, this.listY, this.listW, this.listH)) {
            this.scroll = Mth.clamp(this.scroll - (int) Math.signum(scrollY), 0,
                    Math.max(0, this.filtered.size() - this.visibleRows));
            return true;
        }
        if (this.inside(mouseX, mouseY, this.cartX, this.cartY, this.cartW, this.cartH)) {
            this.cartScroll = Mth.clamp(this.cartScroll - (int) Math.signum(scrollY), 0,
                    Math.max(0, this.cart.size() - this.cartVisible));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!this.canvasFitsFixedPanel()) {
            return keyCode == 256 && super.keyPressed(keyCode, scanCode, modifiers);
        }
        if (panelTab() && hasPanelModules()
                && ClientWeaponModPanelModules.keyPressed(keyCode, scanCode, modifiers, this.buildPanelView())) {
            return true;
        }
        // 强化页输入框聚焦时优先转发（照购买页 search / qtyEdit 的写法）：回车收下数字，
        // Esc 不吞，交给 super 走原版「关界面」——与搜索框保持一致，玩家不会觉得 Esc 失灵
        if (this.upgradeInputFocused()) {
            EditBox box = this.focusedUpgradeBox();
            if (box != null) {
                if (keyCode == 257 || keyCode == 335) {
                    this.commitUpgradeInput();
                    return true;
                }
                if (keyCode != 256) {
                    box.keyPressed(keyCode, scanCode, modifiers);
                    return true;
                }
            }
        }
        // 数量输入中：回车确认、Esc 取消，其余按键交给输入框
        if (this.editingRow >= 0 && this.qtyEdit.isFocused()) {
            if (keyCode == 257 || keyCode == 335) {
                this.commitQtyEdit();
                return true;
            }
            if (keyCode == 256) {
                this.hideQtyEdit();
                return true;
            }
            return this.qtyEdit.keyPressed(keyCode, scanCode, modifiers);
        }
        // 搜索框聚焦时吞掉除 Esc 之外的所有按键，避免按 e 直接把界面关掉
        if (this.search != null && this.search.isFocused() && keyCode != 256) {
            this.search.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (!this.canvasFitsFixedPanel()) {
            return false;
        }
        if (this.upgradeInputFocused()) {
            EditBox box = this.focusedUpgradeBox();
            return box != null && box.charTyped(codePoint, modifiers);
        }
        if (this.editingRow >= 0 && this.qtyEdit.isFocused()) {
            return this.qtyEdit.charTyped(codePoint, modifiers);
        }
        if (this.search != null && this.search.isFocused()) {
            this.search.charTyped(codePoint, modifiers);
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    /** 关闭界面：先通知槽位面板模块清理自身状态（弹层/待回请求），再走原版关闭逻辑。 */
    @Override
    public void onClose() {
        if (hasPanelModules()) {
            ClientWeaponModPanelModules.onScreenClosed(this.buildPanelView());
        }
        super.onClose();
    }

    /** 服务端确认购买成功后清空购物车；在出售页时只把待售滚动位置归零（待售区已由服务端清空并同步）。 */
    public void onPurchaseSuccess() {
        if (this.tab == TeshinShopMenu.TAB_SELL) {
            this.sellScroll = 0;
            return;
        }
        this.cart.clear();
        this.cartScroll = 0;
    }

    private void sendPurchase() {
        if (this.cart.isEmpty()) {
            return;
        }
        List<ShopBuyC2SPacket.Line> lines = new ArrayList<>(this.cart.size());
        for (Map.Entry<Integer, Integer> line : this.cart.entrySet()) {
            ShopCatalogManager.Entry entry = this.entryAt(line.getKey());
            if (entry == null) {
                continue;
            }
            lines.add(new ShopBuyC2SPacket.Line(entry.id(), line.getValue()));
        }
        if (lines.isEmpty()) {
            return;
        }
        WorkbenchNet.sendShopBuy(lines);
    }

    /** 某一行当前显示的数量：记住上次填过的值，勾选状态变化不会把它打回 1。 */
    private int quantityOf(int index) {
        return this.quantities.getOrDefault(index, 1);
    }

    private void setQuantity(int index, int count) {
        int clamped = Mth.clamp(count, 1, ShopBuyC2SPacket.MAX_COUNT_PER_LINE);
        this.quantities.put(index, clamped);
        if (this.cart.containsKey(index)) {
            this.cart.put(index, clamped);
        }
    }

    private void toggle(int index) {
        if (this.cart.containsKey(index)) {
            this.cart.remove(index);
        } else {
            this.cart.put(index, this.quantityOf(index));
        }
        this.cartScroll = Mth.clamp(this.cartScroll, 0, Math.max(0, this.cart.size() - this.cartVisible));
    }

    private void step(int index, int delta) {
        int next = this.quantityOf(index) + delta;
        if (next <= 0) {
            // 减到 0 等于取消勾选，数量回到 1，下次勾选从 1 开始
            this.cart.remove(index);
            this.quantities.put(index, 1);
        } else {
            this.setQuantity(index, next);
        }
        this.cartScroll = Mth.clamp(this.cartScroll, 0, Math.max(0, this.cart.size() - this.cartVisible));
    }

    private int rowAt(double mouseX, double mouseY) {
        double rx = mouseX - (this.leftPos + this.listX);
        // 行区从表头下面开始算，点表头不该选中第一行
        double ry = mouseY - (this.topPos + this.listRowsTop());
        if (rx < 0 || rx >= this.listW || ry < 0 || ry >= this.visibleRows * this.rowH) {
            return -1;
        }
        int row = this.scroll + (int) (ry / this.rowH);
        return row < this.filtered.size() ? row : -1;
    }

    private boolean inside(double mouseX, double mouseY, int x, int y, int w, int h) {
        double rx = mouseX - this.leftPos;
        double ry = mouseY - this.topPos;
        return rx >= x && rx < x + w && ry >= y && ry < y + h;
    }

    private void refreshFilterIfNeeded() {
        if (this.search == null) {
            return;
        }
        if (!this.search.getValue().equals(this.loadedQuery)) {
            this.refreshFilter();
        }
    }

    private void refreshFilter() {
        this.queryText = this.search == null ? "" : this.search.getValue();
        this.loadedQuery = this.queryText;
        String query = this.queryText.trim().toLowerCase(Locale.ROOT);
        this.filtered.clear();
        // 商品表来自数据包；每次重建过滤时顺手刷新一次，数据包在进服时已由配方同步下发。
        this.catalog = this.currentCatalog();
        for (int i = 0; i < this.catalog.size(); i++) {
            if (query.isEmpty()
                    || this.catalog.get(i).stack().getHoverName().getString().toLowerCase(Locale.ROOT).contains(query)) {
                this.filtered.add(i);
            }
        }
        this.scroll = 0;
    }

    /** 当前购买页对应商店的商品表；非购买页不加载目录。 */
    private List<ShopCatalogManager.Entry> currentCatalog() {
        ResourceLocation shop = this.menu.activeShop();
        return this.menu.buyTabActive() && shop != null
                ? ShopCatalogManager.entries(shop) : List.of();
    }

    /** 按目录下标取一条商品；越界 / 数据未加载时返回 {@code null}。 */
    private ShopCatalogManager.Entry entryAt(int index) {
        return index >= 0 && index < this.catalog.size() ? this.catalog.get(index) : null;
    }

    /**
     * 购物车按货币分组的总价：{@code 货币物品 → 需要支付的数量}。
     *
     * <p>数据包允许每条商品用不同的货币，所以不能像以前那样把总价压成一个 int。</p>
     */
    private Map<Item, Long> cartCosts() {
        Map<Item, Long> totals = new LinkedHashMap<>();
        for (Map.Entry<Integer, Integer> line : this.cart.entrySet()) {
            ShopCatalogManager.Entry entry = this.entryAt(line.getKey());
            if (entry == null) {
                continue;
            }
            totals.merge(entry.currency(), (long) entry.price() * line.getValue(), Long::sum);
        }
        return totals;
    }

    /** 背包里的钱够不够付这单（各货币分别比较）。 */
    private boolean canAfford(Map<Item, Long> costs) {
        for (Map.Entry<Item, Long> cost : costs.entrySet()) {
            if (this.currencyCount(cost.getKey()) < cost.getValue()) {
                return false;
            }
        }
        return true;
    }

    /** 底部「需要支付」文案已删除（金额改为逐行带货币图标显示）。 */

    /** 玩家背包里某种货币的数量（只用于按钮置灰，不显示出来）。 */
    private long currencyCount(Item currency) {
        if (this.minecraft == null || this.minecraft.player == null) {
            return 0L;
        }
        Inventory inventory = this.minecraft.player.getInventory();
        long total = 0L;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && stack.is(currency)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private String trim(String text, int maxWidth) {
        if (this.font.width(text) <= maxWidth) {
            return text;
        }
        String ellipsis = "...";
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            if (this.font.width(builder.toString() + text.charAt(i) + ellipsis) > maxWidth) {
                break;
            }
            builder.append(text.charAt(i));
        }
        return builder + ellipsis;
    }

    /**
     * 自带绘制层级的输入框。容器按 z=0 依次绘制控件，这里在控件自己的 renderWidget 里
     * 临时把 z 抬到指定层，于是它画在面板之上，而不是被面板盖住。
     */
    private static final class LayeredEditBox extends EditBox {

        private final double layerZ;

        private LayeredEditBox(Font font, int x, int y, int width, int height, Component message, double layerZ) {
            // 浅底去投影：vanilla 内部文字走这个无投影包装字体（度量一致，逻辑不动）
            super(shadowlessFont(font), x, y, width, height, message);
            this.layerZ = layerZ;
            // 浅色圣所主题：原版 EditBox 自带黑底灰边（硬编码），关掉自绘边框，
            // 底色/边框由本类按主题画；文字改深青蓝，浅底深字才可读。
            this.setBordered(false);
            this.setTextColor(COLOR_TEXT);
        }

        @Override
        public void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
            guiGraphics.pose().pushPose();
            guiGraphics.pose().translate(0.0D, 0.0D, this.layerZ);
            int x = this.getX();
            int y = this.getY();
            int w = this.getWidth();
            int h = this.getHeight();
            // 主题浅色底（代替原版黑底），文字由 super 画在其上
            guiGraphics.fill(x, y, x + w, y + h, COLOR_QTY_BG);
            // bordered=false 时 vanilla 文字贴左上(getX/getY)；补 4px 左内边距 + 垂直居中。
            // 点击/拖拽坐标在 mouseClicked/mouseDragged 里同步 -4 补偿，保证光标定位一致。
            guiGraphics.pose().pushPose();
            guiGraphics.pose().translate(4.0D, (h - 8) / 2.0D, 0.0D);
            super.renderWidget(guiGraphics, mouseX, mouseY, partialTick);
            guiGraphics.pose().popPose();
            // 按主题重描一圈：聚焦金色、常态暖金
            int border = this.isFocused() ? COLOR_ACCENT_GOLD : COLOR_FRAME;
            guiGraphics.fill(x - 1, y - 1, x + w + 1, y, border);
            guiGraphics.fill(x - 1, y + h, x + w + 1, y + h + 1, border);
            guiGraphics.fill(x - 1, y, x, y + h, border);
            guiGraphics.fill(x + w, y, x + w + 1, y + h, border);
            guiGraphics.pose().popPose();
        }

        // 渲染时文字 +4px 左内边距；点击/拖拽坐标同步 -4 补偿，光标定位与视觉一致。
        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            return super.mouseClicked(mouseX - 4, mouseY, button);
        }

        @Override
        public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
            return super.mouseDragged(mouseX - 4, mouseY, button, dragX, dragY);
        }
    }

    /** 自带绘制层级的按钮，原理同 LayeredEditBox。 */
    private static final class LayeredButton extends Button {

        private final VanillaGuiPaint paint = new VanillaGuiPaint();
        private final double layerZ;
        private float hoverAnim;

        private LayeredButton(int x, int y, int width, int height, Component message, OnPress onPress, double layerZ) {
            super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
            this.layerZ = layerZ;
        }

        @Override
        protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
            guiGraphics.pose().pushPose();
            guiGraphics.pose().translate(0.0D, 0.0D, this.layerZ);
            // 自绘主题按钮：可用态浅金底 + 深金描边 + 顶缘高光，悬停 eased 提亮 + 暖金辉光；禁用浅灰
            int x = this.getX();
            int y = this.getY();
            int w = this.getWidth();
            int h = this.getHeight();
            this.paint.bind(guiGraphics);
            this.hoverAnim = approach(this.hoverAnim, (this.active && this.isHoveredOrFocused()) ? 1f : 0f);
            float e = ease01(this.hoverAnim);
            if (this.active && e > 0.02f) {
                this.paint.fillRect(new GuiRect(x - 2, y - 2, w + 4, h + 4),
                        withAlpha(COLOR_ACCENT_GOLD, (int) (e * 70)));
            }
            if (this.active) {
                this.paint.rectAndBorder(new GuiRect(x, y, w, h), COLOR_BUTTON, COLOR_ACCENT_GOLD);
            } else {
                this.paint.rectAndBorder(new GuiRect(x, y, w, h), 0xFFE7E1D0, COLOR_FRAME);
            }
            if (this.active && e > 0.02f) {
                this.paint.fillRect(new GuiRect(x + 1, y + 1, w - 2, h - 2),
                        withAlpha(COLOR_BUTTON_HOVER, (int) (e * 255)));
            }
            if (this.active) {
                guiGraphics.fill(x + 1, y + 1, x + w - 1, y + 2,
                        e > 0.5f ? COLOR_ACCENT_GOLD_BRIGHT : COLOR_ACCENT_GOLD);
            }
            Font font = Minecraft.getInstance().font;
            int color = this.active ? COLOR_TEXT : COLOR_TEXT_DIM;
            // 浅金底不用投影字（drawCenteredString 默认带投影，会在浅底上留深色虚影）：手算居中 + 无投影
            Component msg = this.getMessage();
            guiGraphics.drawString(font, msg, x + w / 2 - font.width(msg) / 2, y + (h - 8) / 2, color, false);
            guiGraphics.pose().popPose();
        }
    }
}
