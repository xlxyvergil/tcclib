package com.xlxyvergil.xlvlib.client.modding;

/**
 * XLCC 改装页模块盒内的纯几何计算（XLVLib 严格槽位面板模块 API）。
 *
 * <p>本类<b>不依赖 Minecraft / XLVLib / Forge</b>，只做整数运算，便于离线用同一份代码做纯数值自检。
 * 所有对外坐标都是<b>XLCC 模块盒内相对坐标</b>：原点 = XLVLib 按 {@code order()} 分配给 XLCC 的模块盒左上角，
 * 其面板相对坐标为 {@code (inventoryCenterX - availW / 2, moduleTop)}（见 {@link #boxX()} / {@link #boxY()}）。
 * 这与 {@code WeaponModPanelLayout} 的本地坐标同一套；屏幕坐标 = {@code leftPos/topPos + moduleBox.x()/y() + 本地坐标}。
 * 库再把盒原点加回槽位、武器格与默认托盘：真实 {@code Slot} 的面板坐标 = 盒原点 + 本地坐标。</p>
 *
 * <p>模块盒尺寸（{@code ModdingPanelModule#size}）：宽 = 右侧内容区全宽
 * {@code panelW - PANEL_PAD - modInventoryX}（= {@link #availW()}）；库把整个模块盒以玩家背包网格中轴
 * （{@code modInventoryX + 81}）水平居中，因此盒 x = 中轴 - 盒宽/2；
 * 高 = 模块区域顶部到 XLCC 槽群下沿（= 本地 {@link #clusterBottom()} = 96）。武器格归库固定在全部模块上方，
 * 库保留 18px 武器格与 10px 间距后，所有模块从面板坐标 {@code moduleTop() = 26 + 18 + 10 = 54} 开始；
 * 盒 y = 模块区域顶部（{@link #MODULE_TOP}），后续 order=2 的模块由库排在 10px 间隔之后。</p>
 *
 * <p>本类只计算 XLCC 自己认领的 10 个槽位（8 普通 + 1 特殊 + 1 赋能）的视觉位置；视觉下标 0..7 = normal 0..7、
 * 8 = special 0、9 = arcane 0。它不读取总槽位数、也不为其它模组的额外槽组计算坐标（额外未认领槽由库按
 * {@code ModdingPanelModule} 的 {@code defaultTray} 预留空隙竖列放置）。XLCC 三个槽组的注册结构校验
 * 在 {@link ModdingPanelModule#layout} 中完成；本类只负责尺寸兜底与几何：
 * {@code panelW < 300}、{@code panelH < 224} 或剩余宽度不足时 {@link #compute(int, int, int)} 返回 {@code null}，
 * 模块随之返回 {@code null} / 抛出 {@code IllegalStateException}——新库把任何尺寸/布局错误视为硬错误，
 * <b>没有旧布局回退</b>。</p>
 *
 * <p>几何（盒内相对坐标，{@code availW = (panelW - 8) - invX}，{@code avail = contentBottom - contentTop}）：</p>
 * <pre>
 * extra = availW - 180
 * colPitch = clamp(28 + floor(extra / 12), 28, 34)
 * weaponGap = clamp(18 + floor(extra / 16), 18, 24)
 * rightGap = clamp(24 + floor(extra / 10), 24, 32)
 * totalW = 18 + weaponGap + (3*colPitch + 18) + rightGap + 18
 * clusterLeft = floor((availW - totalW) / 2)      // 面板坐标 = invX + clusterLeft
 * clusterTop = BUTTON_TOP_LIFT = 30（固定在模块顶部排布，不再按剩余高度垂直居中）
 * clusterBottom = clusterTop + 66
 * normalX(c) = clusterLeft + 18 + weaponGap + c*colPitch
 * rightX = clusterLeft + 18 + weaponGap + 3*colPitch + 18 + rightGap
 * weaponX/Y = clusterLeft, clusterTop + 24
 * HUD 中心 X = 普通 8 槽网格水平中心；Catalyst 按钮与容量文字均在其上方居中堆叠
 * buttonY = clusterTop - 30；容量文字 Y = clusterTop - 11（位于第一排极性图标上方）
 * </pre>
 */
public final class ModdingPageLayout {

    /** 低于此宽度或高度不接管布局（新库视为尺寸硬错误）。 */
    public static final int MIN_PANEL_WIDTH = 300;
    public static final int MIN_PANEL_HEIGHT = 224;

    /** 面板右内边距（与 XLVLib WeaponModPanelFrame.PANEL_PAD 一致）。 */
    public static final int PANEL_PAD = 8;
    /** 内容区顶部（面板坐标基准）。 */
    public static final int CONTENT_TOP = 26;
    /** 库在模块上方保留的武器区高度：18px 武器格 + 10px 间距。 */
    public static final int WEAPON_AREA_HEIGHT = 28;
    /** 模块盒上缘的面板相对 Y = 内容顶部 + 武器区高度。 */
    public static final int MODULE_TOP = CONTENT_TOP + WEAPON_AREA_HEIGHT;
    /** 状态行高度。 */
    public static final int STATUS_H = 18;
    /** 状态行与槽群的最小间隙。 */
    public static final int STATUS_GAP = 4;
    /** 极性格边长。 */
    public static final int ICON_SIZE = 10;
    /** 极性格与槽位的额外间隙语义常量（iconY = slotY - 12 = -(ICON_SIZE + ICON_GAP)）。 */
    public static final int ICON_GAP = 2;
    /** 槽位边长（与库现有约定一致）。 */
    public static final int SLOT_SIZE = 18;
    /** 两行普通槽的行距。 */
    public static final int ROW_PITCH = 36;
    /** 槽群总高度：武器 18 + 间距 + 两行普通槽；= clusterBottom - clusterTop。 */
    public static final int CLUSTER_HEIGHT = 66;

    /** 期望的改装位总数：普通 8 + 特殊 1 + 赋能 1。 */
    public static final int MOD_SLOT_COUNT = 10;
    /** 拥有极性的槽位数量：ordinal 0..8（普通 8 + 特殊功能槽 1）；赋能槽没有极性。 */
    public static final int POLARITY_SLOT_COUNT = 9;
    /** 普通槽数量（4 列 × 2 行）。 */
    public static final int NORMAL_COUNT = 8;
    /** 普通槽列数。 */
    public static final int NORMAL_COLUMNS = 4;
    /** 特殊槽（右列下行）的全局 ordinal。 */
    public static final int SPECIAL_ORDINAL = 8;
    /** 赋能槽（右列上行）的全局 ordinal。 */
    public static final int ARCANE_ORDINAL = 9;
    /** 武器槽的菜单 ordinal（{@code TeshinShopMenu.MOD_WEAPON_SLOT}，不是极性槽，不画极性格）。 */
    public static final int WEAPON_ORDINAL = 42;

    /** Orokin Catalyst 按钮尺寸。 */
    public static final int BUTTON_W = 96;
    public static final int BUTTON_H = 16;

    /** 左侧属性列固定几何（面板相对；由 XLVLib 按 frame.stats* 自己绘制，XLCC 模块不读取）。 */
    public static final int STATS_X = 8;
    public static final int STATS_GAP = 6;
    public static final int STATS_BOTTOM_PAD = 8;

    /** 极性格相对槽位左上角的绘制偏移：图标在 (slotX+3, slotY-12)。 */
    public static final int ICON_DX = 3;
    public static final int ICON_DY = -12;

    /**
     * 极性格可点击命中区（相对槽位左上角，半开区间）：{@code [slotX+1, slotX+17) × [slotY-14, slotY-2)}，
     * 即 16×12，比 10×10 的可见图标宽/高，便于点击但不与槽位物品的悬停区重叠。
     */
    public static final int ICON_HIT_MIN_DX = 1;
    public static final int ICON_HIT_MAX_DX = 17;
    public static final int ICON_HIT_MIN_DY = -14;
    public static final int ICON_HIT_MAX_DY = -2;

    /** 状态行文字相对状态行顶部的 Y 偏移（18 行内垂直居中 8px 字体）。 */
    public static final int STATUS_TEXT_Y_OFFSET = (STATUS_H - 8) / 2;
    /** 容量文字顶部相对普通槽群上缘（第一排极性图标上沿）的上移量：文字 8px + 下方 3px 间隙。 */
    public static final int STATUS_TEXT_LIFT = 11;
    /** 容量悬停命中区顶部相对文字顶部的上探量。 */
    public static final int STATUS_HIT_PAD = 1;
    /** 容量悬停命中区高度：包住 8px 文字及上下各 1px，不侵占下方武器槽。 */
    public static final int STATUS_HIT_H = 10;
    /** Orokin Catalyst 按钮顶部相对普通槽群上缘的上移量：下方容量行 11px + 间隔 3px + 按钮 16px。 */
    public static final int BUTTON_TOP_LIFT = 30;

    private final boolean[] localPolarity;
    private final int panelW;
    private final int panelH;
    private final int invX;
    private final int avail;
    private final int availW;
    private final int extra;
    private final int colPitch;
    private final int weaponGap;
    private final int rightGap;
    private final int totalW;
    private final int clusterLeft;
    private final int clusterTop;
    private final int clusterBottom;
    private final int[] normalX;
    private final int rightX;
    private final int weaponX;
    private final int weaponY;
    private final int[] slotX;
    private final int[] slotY;
    private final int[] iconX;
    private final int[] iconY;
    private final int buttonX;
    private final int buttonY;
    private final int buttonW;
    private final int buttonH;
    /** 容量文字与 Catalyst 按钮的共同水平中心：普通 8 槽网格中心（盒内本地坐标）。 */
    private final int hudCenterX;

    private ModdingPageLayout(int panelW, int panelH, int invX) {
        this.localPolarity = null;
        this.panelW = panelW;
        this.panelH = panelH;
        this.invX = invX;

        // ---- 盒外（面板相对）派生量：只用于确定盒子在面板中的原点与可用空间 ----
        int boxPanelX = invX;                   // 模块区域左缘面板相对 X = modInventoryX（盒以背包中轴居中）
        int boxPanelY = MODULE_TOP;             // 武器格固定在所有模块上方，模块盒从其下方开始
        int innerRight = panelW - PANEL_PAD;    // 面板右内缘
        int contentBottom = (panelH - 84) - 6; // 内容区底边（面板相对）= invGridY - 6（底部无池条，背包区只留 PAD）
        this.avail = contentBottom - boxPanelY;
        this.availW = innerRight - boxPanelX;
        this.extra = this.availW - 180;

        // ---- 以下全部为盒内本地坐标（面板坐标 - 盒原点 (boxPanelX, boxPanelY)） ----
        this.colPitch = clamp(28 + Math.floorDiv(this.extra, 12), 28, 34);
        this.weaponGap = clamp(18 + Math.floorDiv(this.extra, 16), 18, 24);
        this.rightGap = clamp(24 + Math.floorDiv(this.extra, 10), 24, 32);
        this.totalW = SLOT_SIZE + this.weaponGap + (3 * this.colPitch + SLOT_SIZE) + this.rightGap + SLOT_SIZE;
        this.clusterLeft = Math.floorDiv(this.availW - this.totalW, 2);

        // 模块盒紧接武器格下方 10px 开始；内部不再按剩余高度居中，紧凑地从盒顶向下排布：
        // Catalyst 按钮 y=0..16、容量文字 y=19..27、极性图标 y=30..40、槽群 y=42..96、托盘 y=30..96。
        this.clusterTop = BUTTON_TOP_LIFT;
        this.clusterBottom = this.clusterTop + CLUSTER_HEIGHT;

        this.normalX = new int[NORMAL_COLUMNS];
        int firstNormalX = this.clusterLeft + SLOT_SIZE + this.weaponGap;
        for (int col = 0; col < NORMAL_COLUMNS; col++) {
            this.normalX[col] = firstNormalX + col * this.colPitch;
        }
        this.rightX = firstNormalX + 3 * this.colPitch + SLOT_SIZE + this.rightGap;

        // 武器槽（菜单 ordinal 42）：最左并垂直居中于槽群（clusterTop+24）；不显示极性格。
        this.weaponX = this.clusterLeft;
        this.weaponY = this.clusterTop + 24;

        this.slotX = new int[MOD_SLOT_COUNT];
        this.slotY = new int[MOD_SLOT_COUNT];
        this.iconX = new int[MOD_SLOT_COUNT];
        this.iconY = new int[MOD_SLOT_COUNT];
        // 普通 ordinal 0..7：col=i%4, row=i/4；槽 (normalX(col), clusterTop+12+row*36)，图标 (normalX+3, clusterTop+row*36)。
        for (int ordinal = 0; ordinal < NORMAL_COUNT; ordinal++) {
            int col = ordinal % NORMAL_COLUMNS;
            int row = ordinal / NORMAL_COLUMNS;
            this.slotX[ordinal] = this.normalX[col];
            this.slotY[ordinal] = this.clusterTop + 12 + row * ROW_PITCH;
            this.iconX[ordinal] = this.normalX[col] + ICON_DX;
            this.iconY[ordinal] = this.clusterTop + row * ROW_PITCH;
        }
        // 特殊槽 ordinal 8：槽 (rightX, clusterTop+48)，极性格 (rightX+3, clusterTop+36)（右列下行）。
        this.slotX[SPECIAL_ORDINAL] = this.rightX;
        this.slotY[SPECIAL_ORDINAL] = this.clusterTop + 48;
        this.iconX[SPECIAL_ORDINAL] = this.rightX + ICON_DX;
        this.iconY[SPECIAL_ORDINAL] = this.clusterTop + 36;
        // 赋能槽 ordinal 9：槽 (rightX, clusterTop+12)，极性格 (rightX+3, clusterTop)（右列上行）。
        this.slotX[ARCANE_ORDINAL] = this.rightX;
        this.slotY[ARCANE_ORDINAL] = this.clusterTop + 12;
        this.iconX[ARCANE_ORDINAL] = this.rightX + ICON_DX;
        this.iconY[ARCANE_ORDINAL] = this.clusterTop;

        // HUD 属于 XLCC 模块，居中堆叠在本模块普通 8 槽网格上方：Catalyst 按钮 → 容量文字 → 第一排极性图标/槽位。
        // 容量文字底边距图标上沿 3px；按钮底边距容量文字顶边 3px。武器格由 XLVLib 在模块外自行管理。
        int gridLeft = this.normalX[0];
        int gridRight = this.normalX[NORMAL_COLUMNS - 1] + SLOT_SIZE;
        this.hudCenterX = (gridLeft + gridRight) / 2;
        this.buttonW = BUTTON_W;
        this.buttonH = BUTTON_H;
        this.buttonX = this.hudCenterX - BUTTON_W / 2;
        this.buttonY = Math.max(0, this.clusterTop - BUTTON_TOP_LIFT);
    }

    /**
     * 纯数值计算布局。
     *
     * @param panelW 面板宽（来自 {@code WeaponModPanelFrame#panelW()} / {@code WeaponModPanelView#panelW()}）
     * @param panelH 面板高
     * @param invX   改装页背包网格左缘（{@code WeaponModPanelFrame#modInventoryX()} / 视图同名访问器；即模块盒面板相对 X）
     * @return 布局；{@code panelW < 300}、{@code panelH < 224} 或输入空间不足以容纳内容时返回 {@code null}
     */
    public static ModdingPageLayout compute(int panelW, int panelH, int invX) {
        if (panelW < MIN_PANEL_WIDTH || panelH < MIN_PANEL_HEIGHT) {
            return null;
        }
        // 防御：非法 invX（理论上不会出现）或右侧内容区放不下最小槽群时视为无法布局。
        if (invX < 0 || invX > panelW) {
            return null;
        }
        int availW = (panelW - PANEL_PAD) - invX;
        if (availW < 180) {
            return null;
        }
        return new ModdingPageLayout(panelW, panelH, invX);
    }

    /** Local ordinals stay stable. Side-by-side icons leave the same 30px HUD above three rows. */
    public static ModdingPageLayout grid(int columns, java.util.List<Integer> order, boolean[] polarizable) {
        int n = order.size();
        if (columns < 1 || columns > 4 || n == 0 || n > 3 * columns || n != polarizable.length
                || new java.util.HashSet<>(order).size() != n || order.stream().anyMatch(i -> i < 0 || i >= n))
            throw new IllegalArgumentException("Expected a complete local permutation, at most 4x3");
        return new ModdingPageLayout(columns, order, polarizable);
    }
    private ModdingPageLayout(int columns, java.util.List<Integer> order, boolean[] polarizable) {
        localPolarity = polarizable.clone();
        panelW = panelH = invX = extra = weaponGap = rightGap = rightX = weaponX = weaponY = 0;
        avail = clusterBottom = 96;
        availW = 180;
        clusterTop = BUTTON_TOP_LIFT;
        colPitch = 42;
        totalW = columns * colPitch;
        clusterLeft = (availW - totalW) / 2;
        normalX = new int[columns];
        slotX = new int[order.size()]; slotY = new int[order.size()];
        iconX = new int[order.size()]; iconY = new int[order.size()];
        for (int v = 0; v < order.size(); v++) {
            int i = order.get(v);
            slotX[i] = clusterLeft + v % columns * colPitch + 19;
            slotY[i] = clusterTop + 2 + v / columns * 22;
            iconX[i] = slotX[i] - 14;
            iconY[i] = slotY[i] + 3;
        }
        hudCenterX = availW / 2;
        buttonX = hudCenterX - BUTTON_W / 2; buttonY = 0;
        buttonW = BUTTON_W; buttonH = BUTTON_H;
    }
    public int count() { return slotX.length; }
    public boolean polarizable(int i) { return localPolarity == null ? i < POLARITY_SLOT_COUNT : localPolarity[i]; }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    // ------------------------------------------------------------------ 几何访问器

    public int panelW() {
        return this.panelW;
    }

    public int panelH() {
        return this.panelH;
    }

    /** 库现有 {@code modInventoryX()} 值（面板相对）。 */
    public int invX() {
        return this.invX;
    }

    /** XLCC 模块盒左上角的面板相对 X = 背包中轴 ({@code invX + 81}) - 盒宽/2，即 {@code moduleBox(MODULE_ID).x()}。 */
    public int boxX() {
        return this.invX + 81 - this.availW / 2;
    }

    /** XLCC 模块盒左上角的面板相对 Y（= moduleTop = 54；即库 {@code moduleBox(MODULE_ID).y()}，order=1 排在武器格下方首位）。 */
    public int boxY() {
        return MODULE_TOP;
    }

    /** 模块可用高度（面板坐标 contentBottom - moduleTop；不含库自理的上方武器格区）。 */
    public int avail() {
        return this.avail;
    }

    /** 右侧内容区宽度 = 模块盒宽 = panelW - PANEL_PAD - invX。 */
    public int availW() {
        return this.availW;
    }

    public int extra() {
        return this.extra;
    }

    public int colPitch() {
        return this.colPitch;
    }

    public int weaponGap() {
        return this.weaponGap;
    }

    public int rightGap() {
        return this.rightGap;
    }

    public int totalW() {
        return this.totalW;
    }

    /** 槽群左缘（盒内本地 X）。 */
    public int clusterLeft() {
        return this.clusterLeft;
    }

    /** 槽群上缘（盒内本地 Y）。 */
    public int clusterTop() {
        return this.clusterTop;
    }

    /** 槽群底边（盒内本地 Y）= clusterTop + 66；同时也是 XLCC 模块盒的声明高度。 */
    public int clusterBottom() {
        return this.clusterBottom;
    }

    public int normalX(int col) {
        return this.normalX[clamp(col, 0, this.normalX.length - 1)];
    }

    /** 普通槽 4 列的盒内本地 X 副本。 */
    public int[] normalX() {
        return this.normalX.clone();
    }

    public int rightX() {
        return this.rightX;
    }

    /** 武器槽（菜单 ordinal 42）盒内本地 X。 */
    public int weaponX() {
        return this.weaponX;
    }

    /** 武器槽（菜单 ordinal 42）盒内本地 Y。 */
    public int weaponY() {
        return this.weaponY;
    }

    /** 第 {@code ordinal} 个极性槽（0..9）的盒内本地 X；越界抛 {@link IndexOutOfBoundsException}（仅编程错误）。 */
    public int slotX(int ordinal) {
        return this.slotX[ordinal];
    }

    /** 第 {@code ordinal} 个极性槽（0..9）的盒内本地 Y。 */
    public int slotY(int ordinal) {
        return this.slotY[ordinal];
    }

    /** 10 个 XLCC 视觉槽位的盒内本地 X 副本（视觉下标索引：0..7 普通、8 特殊、9 赋能）。 */
    public int[] slotX() {
        return this.slotX.clone();
    }

    /** 10 个极性槽的盒内本地 Y 副本（ordinal 索引）。 */
    public int[] slotY() {
        return this.slotY.clone();
    }

    /** 第 {@code ordinal} 个极性格的绘制 X（盒内本地 = slotX + 3）。 */
    public int iconX(int ordinal) {
        return this.iconX[ordinal];
    }

    /** 第 {@code ordinal} 个极性格的绘制 Y（盒内本地 = slotY - 12）。 */
    public int iconY(int ordinal) {
        return this.iconY[ordinal];
    }

    public int[] iconX() {
        return this.iconX.clone();
    }

    public int[] iconY() {
        return this.iconY.clone();
    }

    /** Catalyst 按钮左缘（盒内本地）：以普通 8 槽网格中心居中。 */
    public int buttonX() {
        return this.buttonX;
    }

    /** Catalyst 按钮上缘（盒内本地）= clusterTop - 30；位于容量显示上方、极性图标上方。 */
    public int buttonY() {
        return this.buttonY;
    }

    public int buttonW() {
        return this.buttonW;
    }

    public int buttonH() {
        return this.buttonH;
    }

    // ------------------------------------------------------------------ 状态行 / 命中区（全部盒内本地坐标）

    /** HUD 水平中心（盒内本地）= 普通 8 槽网格中心。 */
    public int hudCenterX() {
        return this.hudCenterX;
    }

    /** 容量悬停命中区顶 Y（盒内本地）：文字顶部上探 1px。 */
    public int statusY() {
        return this.statusTextY() - STATUS_HIT_PAD;
    }

    /** 容量文字绘制 Y（盒内本地）= clusterTop - 11，位于普通槽与极性图标上方。 */
    public int statusTextY() {
        return this.clusterTop - STATUS_TEXT_LIFT;
    }

    /**
     * 极性格命中：{@code relX/relY} 为相对 XLCC 模块盒左上角的整数像素。
     * 命中区 {@code [slotX+1, slotX+17) × [slotY-14, slotY-2)}，覆盖 10×10 图标及周边。
     */
    public boolean isOverIcon(int ordinal, int relX, int relY) {
        if (ordinal < 0 || ordinal >= count() || !polarizable(ordinal)) return false;
        if (localPolarity != null) return relX >= iconX[ordinal] - 2 && relX < iconX[ordinal] + 12
                && relY >= iconY[ordinal] - 2 && relY < iconY[ordinal] + 12;
        if (ordinal >= POLARITY_SLOT_COUNT) {
            return false;
        }
        int sx = this.slotX[ordinal];
        int sy = this.slotY[ordinal];
        return relX >= sx + ICON_HIT_MIN_DX && relX < sx + ICON_HIT_MAX_DX
                && relY >= sy + ICON_HIT_MIN_DY && relY < sy + ICON_HIT_MAX_DY;
    }

    /** 命中的极性格 ordinal（0..9）；没有返回 -1。命中区互不重叠，按 ordinal 升序返回首个。 */
    public int iconAt(int relX, int relY) {
        for (int ordinal = 0; ordinal < count(); ordinal++) {
            if (this.isOverIcon(ordinal, relX, relY)) {
                return ordinal;
            }
        }
        return -1;
    }

    /** Catalyst 按钮命中（盒内本地）：{@code [buttonX, buttonX+96) × [buttonY, buttonY+16)}。 */
    public boolean isOverButton(int relX, int relY) {
        return relX >= this.buttonX && relX < this.buttonX + this.buttonW
                && relY >= this.buttonY && relY < this.buttonY + this.buttonH;
    }

    /**
     * 容量汇总文字命中（盒内本地）：以普通槽网格中心居中、宽 {@code textWidth}、高 {@value #STATUS_HIT_H}。
     * {@code textWidth} 由调用方按当前字体实时测量（容量文字 + 实际显示的“超容”短词）。
     */
    public boolean isOverStatusText(int relX, int relY, int textWidth) {
        if (textWidth <= 0) {
            return false;
        }
        int left = this.hudCenterX() - textWidth / 2;
        return relX >= left && relX < left + textWidth
                && relY >= this.statusY() && relY < this.statusY() + STATUS_HIT_H;
    }
}
