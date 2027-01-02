package com.xlxyvergil.xlvlib.client.modding;

import com.xlxyvergil.xlvlib.modding.ModdingCapacity;
import com.xlxyvergil.xlvlib.modding.ModdingMetadata;
import com.xlxyvergil.xlvlib.modding.ModdingMetadataResolver;
import com.xlxyvergil.xlvlib.modding.ModdingPolarity;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * 通用卡牌改装 tooltip 行（不绑定任何内容模组）：
 * 对带合法 {@code xlvlib_modding} 元数据的 {@code WeaponModItem} 追加「极性」与「当前等级基础容量消耗」两行；
 * 元数据声明却缺失/非法的卡输出红色诊断行；豁免卡不加任何行。全部行先经语言键存在性检查，缺失键不显示原始 key。
 */
public final class ModdingTooltips {

    /** 卡极性行语言键（{@code §7极性：§f%s}）。 */
    public static final String MOD_POLARITY_KEY = "xlvlib.tooltip.mod_polarity";
    /** 卡极性标签语言键（{@code §7极性：}，不带极性名；图标 tooltip 行用「标签 + 图标」形式）。 */
    public static final String MOD_POLARITY_LABEL_KEY = "xlvlib.tooltip.mod_polarity_label";
    /** 基础容量消耗行语言键（{@code §7基础容量消耗：§e%s}）。 */
    public static final String CAPACITY_BASE_KEY = "xlvlib.tooltip.capacity_base";
    /** 元数据缺失/非法的红色诊断行语言键。 */
    public static final String MODDING_INVALID_KEY = "xlvlib.tooltip.modding_invalid";

    private ModdingTooltips() {
    }

    /** 极性行（未烘焙格式码的 Component）；文本匹配/图标替换可复用同一份构造。 */
    public static Component polarityLine(ModdingPolarity polarity) {
        return Component.translatable(MOD_POLARITY_KEY, Component.translatable(polarity.translationKey()));
    }

    /** 极性标签（未烘焙格式码的 {@code §7极性：}，不含极性名）；图标 tooltip 行的左侧文案。 */
    public static Component polarityLabel() {
        return Component.translatable(MOD_POLARITY_LABEL_KEY);
    }

    /**
     * 追加通用卡牌元数据行。
     *
     * @param stack        被提示的物品栈
     * @param fusionLevel  卡牌内部等级（0 起）；容量档位 = max(0, level) + 1
     * @param lines        输出列表
     */
    public static void appendModdingLines(ItemStack stack, int fusionLevel, List<Component> lines) {
        ModdingMetadataResolver.Resolution resolution = ModdingMetadataResolver.resolve(stack);
        if (resolution.isExempt()) {
            return;
        }
        Language language = Language.getInstance();
        if (resolution.isMissingMetadata()) {
            if (language.has(MODDING_INVALID_KEY)) {
                lines.add(Component.literal(Component.translatable(MODDING_INVALID_KEY).getString()));
            }
            return;
        }
        ModdingMetadata metadata = resolution.metadata();
        if (metadata == null) {
            return;
        }
        ModdingPolarity polarity = metadata.polarity();
        if (language.has(MOD_POLARITY_KEY) && language.has(polarity.translationKey())) {
            lines.add(Component.literal(polarityLine(polarity).getString()));
        }
        if (language.has(CAPACITY_BASE_KEY)) {
            long base = ModdingCapacity.baseCost(metadata, Math.max(0, fusionLevel) + 1);
            lines.add(Component.literal(Component.translatable(CAPACITY_BASE_KEY, Long.toString(base)).getString()));
        }
    }
}
