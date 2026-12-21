package com.xlxyvergil.tcclib.weapon.api;

import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * 单个变体的行为画像：变体 id（path 部分）+ 武器类型准入限制 + 数据包声明的槽位归属。
 *
 * @param variantId   变体 id 的 path 部分（如 {@code chamber_prime}）
 * @param restriction 武器类型准入限制，非 null
 * @param slotGroups  变体定义 {@code slotGroups} 声明的槽组（保序不可变）；空集合表示未声明槽位归属，
 *                    对应改装件不允许安装到任何槽
 */
public record WeaponModProfile(String variantId, WeaponRestriction restriction, Set<ResourceLocation> slotGroups) {

    public WeaponModProfile {
        Objects.requireNonNull(variantId, "variantId");
        Objects.requireNonNull(restriction, "restriction");
        Objects.requireNonNull(slotGroups, "slotGroups");
        slotGroups = Collections.unmodifiableSet(new LinkedHashSet<>(slotGroups));
    }

    /** 该变体是否不设武器类型限制。 */
    public boolean unrestricted() {
        return this.restriction.isAny();
    }
}
