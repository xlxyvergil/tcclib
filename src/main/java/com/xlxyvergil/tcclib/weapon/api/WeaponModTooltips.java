package com.xlxyvergil.tcclib.weapon.api;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * 改装件 tooltip 文本工具（公开稳定 API）。
 */
public final class WeaponModTooltips {

    private WeaponModTooltips() {
    }

    /**
     * 等价 tcclib 旧版改装件基类的 {@code formatModifierTooltip} 口径：
     * {@code String.format(valueFormat, value >= 0 ? value : -value)} +
     * {@code tooltip.tcclib.modifier.plus}(非负) / {@code tooltip.tcclib.modifier.take}(负)。
     * 语言键由 tcclib 资源提供，不新增键。
     */
    public static MutableComponent formatModifierTooltip(double value, String valueFormat, Component attrName) {
        String formatted = String.format(valueFormat, value >= 0 ? value : -value);
        String key = value >= 0 ? "tooltip.tcclib.modifier.plus" : "tooltip.tcclib.modifier.take";
        return Component.translatable(key, formatted, attrName);
    }
}
