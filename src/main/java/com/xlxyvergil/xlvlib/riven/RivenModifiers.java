package com.xlxyvergil.xlvlib.riven;

import com.xlxyvergil.xlvlib.weapon.api.WeaponModTooltips;
import com.xlxyvergil.xlvlib.fusion.FusionData;
import com.xlxyvergil.xlvlib.fusion.FusionUpgradeUtil;
import com.xlxyvergil.xlvlib.registry.LibRarities;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import javax.annotation.Nullable;

/**
 * 裂罅词条的数值与文本工具（新体系下只输出修饰符，不再直接写实体属性）。
 *
 * <p>旧版的 {@code MODIFIER_IDS/MODIFIER_NAMES/apply/removeSlotEverywhere/clear/hasAny}
 * 已随旧饰品通道一并删除：词条现在由 {@link RivenItem#collectModifiers} 输出为
 * 原生物品属性修饰符，UUID 由引擎按 {@code xlvlib:mod/<slot>/<variantId>/<key>} 派生。</p>
 */
public final class RivenModifiers {

    private RivenModifiers() {
    }

    /** 词条实际值：基础值按等级缩放（保留 level_scale_blacklist）。 */
    public static double actualValue(RivenAffix affix, @Nullable FusionData fusion) {
        int level = fusion == null ? 0 : fusion.level();
        return FusionUpgradeUtil.getActualValue(affix.value(), level, LibRarities.RIFT, affix.attr());
    }

    /** 格式化一条 tooltip 行（ADDITION 显示平值 {@code %.1f}，其余显示百分比 {@code %.1f%%}）。 */
    public static MutableComponent formatTooltipLine(RivenAffix affix, double shown, Component attrName) {
        boolean flat = affix.operation() == AttributeModifier.Operation.ADD_VALUE;
        return WeaponModTooltips.formatModifierTooltip(flat ? shown : shown * 100.0D,
                flat ? "%.1f" : "%.1f%%", attrName);
    }
}
