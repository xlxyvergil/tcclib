package com.xlxyvergil.tcclib.weapon.api;

import java.util.Objects;

/**
 * 单个变体的行为画像：变体 id（path 部分）+ 该变体的武器类型准入限制。
 *
 * @param variantId   变体 id 的 path 部分（如 {@code chamber_prime}）
 * @param restriction 武器类型准入限制，非 null
 */
public record WeaponModProfile(String variantId, WeaponRestriction restriction) {

    public WeaponModProfile {
        Objects.requireNonNull(variantId, "variantId");
        Objects.requireNonNull(restriction, "restriction");
    }

    /** 该变体是否不设武器类型限制。 */
    public boolean unrestricted() {
        return this.restriction.isAny();
    }
}
