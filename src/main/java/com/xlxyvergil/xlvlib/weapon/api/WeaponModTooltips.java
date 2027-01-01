package com.xlxyvergil.xlvlib.weapon.api;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * 改装件 tooltip 文本工具（公开稳定 API）。
 */
public final class WeaponModTooltips {

    private WeaponModTooltips() {
    }

    public static net.minecraft.ChatFormatting color(com.xlxyvergil.xlvlib.attribute.StaticAttributeModifiers.Color color) {
        if (color == null) return net.minecraft.ChatFormatting.WHITE;
        return switch (color) {
            case GOLD -> net.minecraft.ChatFormatting.GOLD;
            case WHITE -> net.minecraft.ChatFormatting.WHITE;
            case GRAY -> net.minecraft.ChatFormatting.GRAY;
            case BLUE -> net.minecraft.ChatFormatting.BLUE;
            case AQUA -> net.minecraft.ChatFormatting.AQUA;
            case LIGHT_PURPLE -> net.minecraft.ChatFormatting.LIGHT_PURPLE;
            case DARK_PURPLE -> net.minecraft.ChatFormatting.DARK_PURPLE;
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
