package com.xlxyvergil.tcclib.weapon;

import com.xlxyvergil.tcclib.modding.ModdingSlots;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * TCCLib 内置的三个默认槽组（普通 / 特殊 / 赋能）的代码权威定义。
 *
 * <p>槽组不再从数据包读取：这三组由 {@link #registerBuiltins()} 在模组 common 构造期写入
 * {@link WeaponModSlots}，数量固定为 <b>8 / 1 / 1</b>，任何数据包或同名注册都无法删除或改动它们。
 * 颜色、偏移、排序、列数与名称/说明文案键与此前随库分发的 {@code weapon_mod_slots/*.json}
 * 完全一致，不丢失任何视觉元数据。</p>
 *
 * <p>槽组 id 取 {@link ModdingSlots#idOf(int)} 的三个角色 id（默认即 {@code tcclib:normal}、
 * {@code tcclib:special}、{@code tcclib:arcane}），与面板模块的认领 id 保持一致。</p>
 */
public final class WeaponModSlotDefaults {

    public static final int NORMAL_COUNT = 8;
    public static final int SPECIAL_COUNT = 1;
    public static final int ARCANE_COUNT = 1;

    private WeaponModSlotDefaults() {
    }

    /** 按角色顺序返回三组内置定义的只读副本（每次调用新建）。 */
    public static Map<ResourceLocation, WeaponModSlotGroup> builtinGroups() {
        Map<ResourceLocation, WeaponModSlotGroup> out = new LinkedHashMap<>();
        ResourceLocation normal = ModdingSlots.idOf(ModdingSlots.ROLE_NORMAL);
        ResourceLocation special = ModdingSlots.idOf(ModdingSlots.ROLE_SPECIAL);
        ResourceLocation arcane = ModdingSlots.idOf(ModdingSlots.ROLE_ARCANE);
        out.put(normal, WeaponModSlotGroup.builder(normal, NORMAL_COUNT)
                .columns(4)
                .offset(0, 0)
                .order(0)
                .colors(0xFFB08D45, 0xFFF1E9D6, 0xFFB8860B, 0xFFEAE0C4)
                .tooltip("tcclib.shop.mod.slot.normal", "tcclib.shop.mod.slot.normal.desc")
                .build());
        out.put(special, WeaponModSlotGroup.builder(special, SPECIAL_COUNT)
                .columns(1)
                .offset(88, 22)
                .order(20)
                .colors(0xFF7B5EA7, 0xFFF1ECF8, 0xFF7B5EA7, 0xFFEAE0C4)
                .tooltip("tcclib.shop.mod.slot.special", "tcclib.shop.mod.slot.special.desc")
                .build());
        out.put(arcane, WeaponModSlotGroup.builder(arcane, ARCANE_COUNT)
                .columns(1)
                .offset(88, 0)
                .order(30)
                .colors(0xFF1F7A9C, 0xFFE8F4F8, 0xFF1F7A9C, 0xFFEAE0C4)
                .tooltip("tcclib.shop.mod.slot.arcane", "tcclib.shop.mod.slot.arcane.desc")
                .build());
        return Collections.unmodifiableMap(out);
    }

    /** common 初始化期调用：把内置三组代码注册进 {@link WeaponModSlots}（同定义幂等）。 */
    public static void registerBuiltins() {
        for (WeaponModSlotGroup group : builtinGroups().values()) {
            WeaponModSlots.register(group);
        }
    }
}
