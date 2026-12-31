package com.xlxyvergil.xlvlib.weapon.api;

import com.xlxyvergil.xlvlib.attribute.StaticAttributeModifiers;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * 改装件 tooltip 文本工具（公开稳定 API）。
 */
public final class WeaponModTooltips {

    private WeaponModTooltips() {
    }

    /** 静态属性 display 颜色白名单 → 原版格式颜色；null 回退白色。 */
    public static ChatFormatting color(StaticAttributeModifiers.Color color) {
        if (color == null) {
            return ChatFormatting.WHITE;
        }
        return switch (color) {
            case GOLD -> ChatFormatting.GOLD;
            case WHITE -> ChatFormatting.WHITE;
            case GRAY -> ChatFormatting.GRAY;
            case BLUE -> ChatFormatting.BLUE;
            case AQUA -> ChatFormatting.AQUA;
            case LIGHT_PURPLE -> ChatFormatting.LIGHT_PURPLE;
            case DARK_PURPLE -> ChatFormatting.DARK_PURPLE;
        };
    }

    /**
     * 等价 xlvlib 旧版改装件基类的 {@code formatModifierTooltip} 口径：
     * {@code String.format(valueFormat, value >= 0 ? value : -value)} +
     * {@code tooltip.xlvlib.modifier.plus}(非负) / {@code tooltip.xlvlib.modifier.take}(负)。
     * 语言键由 xlvlib 资源提供，不新增键。
     */
    public static MutableComponent formatModifierTooltip(double value, String valueFormat, Component attrName) {
        String formatted = String.format(valueFormat, value >= 0 ? value : -value);
        String key = value >= 0 ? "tooltip.xlvlib.modifier.plus" : "tooltip.xlvlib.modifier.take";
        return Component.translatable(key, formatted, attrName);
    }
}
