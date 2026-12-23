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
        MELEE,
        /** 由 {@link com.xlxyvergil.tcclib.weapon.EquipmentAdapter} 接管的任意其他装备。 */
        EQUIPMENT
    }

    private static final WeaponKind BOW = new WeaponKind(Category.BOW, null, null);
    private static final WeaponKind MELEE = new WeaponKind(Category.MELEE, null, null);

    private final Category category;
    @Nullable
    private final String gunType;
    @Nullable
    private final String equipmentType;

    private WeaponKind(Category category, @Nullable String gunType, @Nullable String equipmentType) {
        this.category = category;
        this.gunType = gunType;
        this.equipmentType = equipmentType;
    }

    /**
     * 枪械类武器。
     *
     * @param normalizedGunType 规范化后的七类之一；{@code null} 表示未知枪型（只接受不设限的限制）
     */
    public static WeaponKind gun(@Nullable String normalizedGunType) {
        return new WeaponKind(Category.GUN, normalizedGunType, null);
    }

    /** 任意其他装备（由适配器声明）；{@code equipmentType} 一般是适配器 id，空值归为 {@code generic}。 */
    public static WeaponKind equipment(@Nullable String equipmentType) {
        String normalized = equipmentType == null || equipmentType.isBlank() ? "generic" : equipmentType;
        return new WeaponKind(Category.EQUIPMENT, null, normalized);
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

    /** 是否为适配器接管的任意装备。 */
    public boolean isEquipment() {
        return this.category == Category.EQUIPMENT;
    }

    /** 仅 EQUIPMENT 时非空：适配器声明的装备类型标识。 */
    @Nullable
    public String equipmentType() {
        return this.equipmentType;
    }

    /** 仅 GUN 且已规范化时非空；未知枪型、弓弩、近战与通用装备返回 {@code null}。 */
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
        return this.category == kind.category && Objects.equals(this.gunType, kind.gunType)
                && Objects.equals(this.equipmentType, kind.equipmentType);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.category, this.gunType, this.equipmentType);
    }

    @Override
    public String toString() {
        if (this.category == Category.BOW) {
            return "WeaponKind[BOW]";
        }
        if (this.category == Category.MELEE) {
            return "WeaponKind[MELEE]";
        }
        return this.category == Category.EQUIPMENT ? "WeaponKind[EQUIPMENT:" + this.equipmentType + "]"
                : "WeaponKind[GUN:" + this.gunType + "]";
    }
}
