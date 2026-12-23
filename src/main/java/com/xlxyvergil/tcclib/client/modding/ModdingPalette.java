package com.xlxyvergil.tcclib.client.modding;

import com.xlxyvergil.tcclib.modding.ModdingPolarity;

/**
 * TCC 改装界面（HUD / 角标 / 按钮 / 弹层 / 图标 tint）的颜色常量表（PLAN 9.2–9.5）。
 *
 * <p>所有颜色均为 ARGB。颜色只在这里集中定义，可整体调色；<b>不修改</b>用户提供的
 * {@code assets/tcc/textures/gui/polarity/*.png} 白色透明原图——图标颜色完全靠绘制前 tint 得到。</p>
 *
 * <p>两套极性配色：</p>
 * <ul>
 *   <li>{@code *_GUI}：象牙浅底改装页上的深色 tint（HUD 极性格、角标 hover 外框）；</li>
 *   <li>{@code *_BRIGHT}：深色物品 tooltip / 极性选择弹层上的亮色 tint。</li>
 * </ul>
 */
public final class ModdingPalette {

    private ModdingPalette() {
    }

    // ------------------------------------------------------------------ 极性格 GUI 暗色 tint（PLAN 9.2）

    public static final int MADURAI_GUI = 0xFFC0392B;
    public static final int VAZARIN_GUI = 0xFF1F8A5B;
    public static final int NARAMON_GUI = 0xFF2563B8;
    public static final int ZENURIK_GUI = 0xFFA06B00;
    public static final int UNAIRU_GUI = 0xFF7338A0;
    public static final int UMBRA_GUI = 0xFF3F3A4A;
    /** 空槽灰色短横 / 空极性中性色。 */
    public static final int EMPTY_MARKER = 0xFF7C8794;

    // ------------------------------------------------------------------ 极性格亮色 tint（PLAN 9.4，tooltip/弹层用）

    public static final int MADURAI_BRIGHT = 0xFFFF6B5E;
    public static final int VAZARIN_BRIGHT = 0xFF48D597;
    public static final int NARAMON_BRIGHT = 0xFF6AAEFF;
    public static final int ZENURIK_BRIGHT = 0xFFF2C94C;
    public static final int UNAIRU_BRIGHT = 0xFFC594FF;
    public static final int UMBRA_BRIGHT = 0xFFD8D2E8;

    // ------------------------------------------------------------------ 容量状态行（PLAN 9.3）

    /** 已用 &lt; 上限：深绿。 */
    public static final int CAPACITY_OK = 0xFF2E7D32;
    /** 已用 == 上限：深金（已满）。 */
    public static final int CAPACITY_FULL = 0xFF9C7210;
    /** 已用 &gt; 上限：深红（超容）。 */
    public static final int CAPACITY_OVER = 0xFFB3261E;

    // ------------------------------------------------------------------ Orokin Catalyst 按钮（象牙金主题）

    public static final int BUTTON_BG = 0xFFF0E2C0;
    public static final int BUTTON_BORDER = 0xFFB8860B;
    public static final int BUTTON_TEXT = 0xFF1E3A4C;
    public static final int BUTTON_HOVER_BG = 0xFFE6D2A2;
    public static final int BUTTON_HOVER_BORDER = 0xFFD4AF37;
    public static final int BUTTON_DISABLED_BG = 0xFFE7E1D0;
    public static final int BUTTON_DISABLED_BORDER = 0xFFB99B5E;
    public static final int BUTTON_DISABLED_TEXT = 0xFF7C8794;

    // ------------------------------------------------------------------ 槽位容量角标（PLAN 9.3）

    /** 同极性：绿底 / 亮绿字。 */
    public static final int BADGE_MATCHED_BG = 0xFF1E5E33;
    public static final int BADGE_MATCHED_TEXT = 0xFFB9F6CA;
    /** 异极性：红褐底 / 暖橙白字。 */
    public static final int BADGE_MISMATCHED_BG = 0xFF7A2E1E;
    public static final int BADGE_MISMATCHED_TEXT = 0xFFFFE0B2;
    /** 空槽或无极性（原价）：中性蓝灰底 / 白字。 */
    public static final int BADGE_NEUTRAL_BG = 0xFF3C4B5C;
    public static final int BADGE_NEUTRAL_TEXT = 0xFFF5F7FA;

    // ------------------------------------------------------------------ 极性格悬停淡色底/外框

    /** 悬停底色 alpha（与对应极性 GUI 色或空槽灰合成浅色底）。 */
    public static final int ICON_HOVER_BG_ALPHA = 0x40;

    // ------------------------------------------------------------------ TCC 自绘槽位（槽组数据缺失时的兜底配色）

    /** 槽位悬停外缘能量蓝辉光（与 TCCLib 默认槽位悬停一致：能量蓝 alpha 60）。 */
    public static final int SLOT_HOVER_GLOW = 0x3C2E7FA8;
    /** 槽组未注册时的兜底暖金边框。 */
    public static final int SLOT_BORDER = 0xFFB08D45;
    /** 槽组未注册时的兜底象牙底色。 */
    public static final int SLOT_FILL = 0xFFF1E9D6;

    // ------------------------------------------------------------------ 极性选择弹层（C3b 使用；OVERLAY_Z=600）

    /** 面板范围淡暗遮罩（alpha 0x50）。 */
    public static final int OVERLAY_MASK = 0x50000000;
    /** 象牙底 / 暖金描边。 */
    public static final int CHOOSER_BG = 0xFFF7F1E0;
    public static final int CHOOSER_BORDER = 0xFFC9A24B;
    public static final int CHOOSER_OPTION_BG = 0xFFFBF7EC;
    public static final int CHOOSER_OPTION_HOVER_BG = 0xFFEAE0C4;
    /** 选中格：能量蓝淡底 + 能量蓝高亮边。 */
    public static final int CHOOSER_OPTION_SELECTED_BG = 0xFFDCE8F2;
    public static final int CHOOSER_OPTION_SELECTED_BORDER = 0xFF2E7FA8;
    /** 当前槽已有极性标记：金色。 */
    public static final int CHOOSER_CURRENT_BORDER = 0xFFD4AF37;
    /** 当前槽已有极性时选项内的“当前/Current”小字：深金（象牙底上可读）。 */
    public static final int CHOOSER_CURRENT_TEXT = 0xFF9C7210;
    /** 普通未选中、未悬停选项格的 1px 暗金描边。 */
    public static final int CHOOSER_OPTION_BORDER = 0xFFD9CBA4;
    public static final int CHOOSER_TITLE = 0xFF1E3A4C;
    public static final int CHOOSER_TEXT = 0xFF1E3A4C;
    public static final int CHOOSER_TEXT_DIM = 0xFF5C7080;
    public static final int CHOOSER_TEXT_OK = 0xFF2E7D32;
    public static final int CHOOSER_TEXT_ERROR = 0xFFB3261E;

    // 弹层底部按钮：确认（可用 = 能量蓝主按钮 / 等待或不可用 = 象牙灰）；取消用象牙底暖金边。
    public static final int CHOOSER_CONFIRM_BG = 0xFF2E7FA8;
    public static final int CHOOSER_CONFIRM_HOVER_BG = 0xFF3A93BF;
    public static final int CHOOSER_CONFIRM_BORDER = 0xFF1F5F80;
    public static final int CHOOSER_CONFIRM_TEXT = 0xFFFFFFFF;
    public static final int CHOOSER_CONFIRM_DISABLED_BG = 0xFFE7E1D0;
    public static final int CHOOSER_CONFIRM_DISABLED_BORDER = 0xFFB99B5E;
    public static final int CHOOSER_CONFIRM_DISABLED_TEXT = 0xFF7C8794;

    /** 面板象牙浅底上的通用深青文字（与 TCCLib 改装页一致）。 */
    public static final int TEXT_DARK = 0xFF1E3A4C;

    // ------------------------------------------------------------------ 查询 / 工具

    /** 某个极性在浅色 GUI 上的暗色 tint；{@code null}/{@link ModdingPolarity#NONE} 返回空槽灰。 */
    public static int guiTint(ModdingPolarity polarity) {
        if (polarity == null) {
            return EMPTY_MARKER;
        }
        return switch (polarity) {
            case MADURAI -> MADURAI_GUI;
            case VAZARIN -> VAZARIN_GUI;
            case NARAMON -> NARAMON_GUI;
            case ZENURIK -> ZENURIK_GUI;
            case UNAIRU -> UNAIRU_GUI;
            case UMBRA -> UMBRA_GUI;
            case NONE -> EMPTY_MARKER;
        };
    }

    /** 某个极性在深色 tooltip / 弹层上的亮色 tint；{@code null}/{@link ModdingPolarity#NONE} 返回空槽灰。 */
    public static int brightTint(ModdingPolarity polarity) {
        if (polarity == null) {
            return EMPTY_MARKER;
        }
        return switch (polarity) {
            case MADURAI -> MADURAI_BRIGHT;
            case VAZARIN -> VAZARIN_BRIGHT;
            case NARAMON -> NARAMON_BRIGHT;
            case ZENURIK -> ZENURIK_BRIGHT;
            case UNAIRU -> UNAIRU_BRIGHT;
            case UMBRA -> UMBRA_BRIGHT;
            case NONE -> EMPTY_MARKER;
        };
    }

    /** 用给定 alpha（0..255）替换颜色的透明度，保留 RGB。 */
    public static int withAlpha(int argb, int alpha) {
        return ((alpha & 0xFF) << 24) | (argb & 0x00FFFFFF);
    }
}
