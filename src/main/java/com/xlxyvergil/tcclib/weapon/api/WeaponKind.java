package com.xlxyvergil.tcclib.weapon.api;

import javax.annotation.Nullable;
import java.util.Objects;

/**
 * 可改装武器的大类与枪型（公开稳定 API）。
 *
 * <p>{@code GUN} 携带规范化后的枪械类型，未知枪型为 {@code null}；
 * {@code BOW} 为弓/弩类远程武器；{@code MELEE} 仅限符合近战武器口径的物品，其余物品不分类。</p>
 */
public final class WeaponKind {

    public enum Category {
        GUN,
        BOW,
        MELEE
    }

    private static final WeaponKind BOW = new WeaponKind(Category.BOW, null);
    private static final WeaponKind MELEE = new WeaponKind(Category.MELEE, null);

    private final Category category;
    @Nullable
    private final String gunType;

    private WeaponKind(Category category, @Nullable String gunType) {
        this.category = category;
        this.gunType = gunType;
    }

    /**
     * 枪械类武器。
     *
     * @param normalizedGunType 规范化后的七类之一；{@code null} 表示未知枪型（只接受不设限的限制）
     */
    public static WeaponKind gun(@Nullable String normalizedGunType) {
        return new WeaponKind(Category.GUN, normalizedGunType);
    }

    /** 近战类武器。 */
    public static WeaponKind melee() {
        return MELEE;
    }

    /** 弓/弩类远程武器（原版 BowItem、CrossbowItem 或使用拉弓/上弩动作的自定义物品）。 */
    public static WeaponKind bow() {
        return BOW;
    }

    public Category category() {
        return this.category;
    }

    public boolean isGun() {
        return this.category == Category.GUN;
    }

    public boolean isMelee() {
        return this.category == Category.MELEE;
    }

    public boolean isBow() {
        return this.category == Category.BOW;
    }

    /** 仅 GUN 且已规范化时非空；未知枪型、弓弩与近战返回 {@code null}。 */
    @Nullable
    public String gunType() {
        return this.gunType;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof WeaponKind kind)) {
            return false;
        }
        return this.category == kind.category && Objects.equals(this.gunType, kind.gunType);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.category, this.gunType);
    }

    @Override
    public String toString() {
        if (this.category == Category.BOW) {
            return "WeaponKind[BOW]";
        }
        return this.category == Category.MELEE ? "WeaponKind[MELEE]" : "WeaponKind[GUN:" + this.gunType + "]";
    }
}
