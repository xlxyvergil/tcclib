package com.xlxyvergil.tcclib.weapon.api;

import javax.annotation.Nullable;
import java.util.Objects;

/**
 * 可改装武器的大类与枪型（公开稳定 API）。
 *
 * <p>{@code GUN} 携带规范化后的枪型（七类之一），未知枪型为 {@code null}；
 * {@code MELEE} 为近战武器。</p>
 */
public final class WeaponKind {

    public enum Category {
        GUN,
        MELEE
    }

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

    public Category category() {
        return this.category;
    }

    public boolean isGun() {
        return this.category == Category.GUN;
    }

    public boolean isMelee() {
        return this.category == Category.MELEE;
    }

    /** 仅 GUN 且已规范化时非空；未知枪型与近战返回 {@code null}。 */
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
        return this.category == Category.MELEE ? "WeaponKind[MELEE]" : "WeaponKind[GUN:" + this.gunType + "]";
    }
}
