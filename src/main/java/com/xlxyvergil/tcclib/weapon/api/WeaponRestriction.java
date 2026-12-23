package com.xlxyvergil.tcclib.weapon.api;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 武器类型准入限制（公开稳定 API）：该变体允许装在哪些武器上。
 *
 * <p>实现均由本接口的静态工厂提供：{@link #any()}、{@link #gunTypes(String...)}、
 * {@link #gunTypes(Set)}、{@link #bowOnly()}、{@link #meleeOnly()}。所有判定 fail closed：{@code kind == null} 一律不接受；
 * 未知枪型（{@code gunType() == null}）只被 {@link #any()} 接受。</p>
 */
public interface WeaponRestriction {

    /** 该武器类型是否被允许；{@code kind == null} 恒 {@code false}。 */
    boolean accepts(@Nullable WeaponKind kind);

    /** 是否不设限（{@link #any()} 的实例返回 {@code true}）。 */
    default boolean isAny() {
        return false;
    }

    /** 是否仅近战（{@link #meleeOnly()} 的实例返回 {@code true}）。 */
    default boolean isMeleeOnly() {
        return false;
    }

    /** 是否仅弓/弩（{@link #bowOnly()} 的实例返回 {@code true}）。 */
    default boolean isBowOnly() {
        return false;
    }

    /** 是否仅接受已注册类型的枪械（不接受弓弩/近战/其他装备/未知枪型）。 */
    default boolean isGunOnly() {
        return false;
    }

    /** 是否仅接受适配器接管的通用装备。 */
    default boolean isEquipmentOnly() {
        return false;
    }

    /** 允许的枪型列表（保序不可变）；不设限或仅近战时为空表。 */
    default List<String> gunTypes() {
        return List.of();
    }

    /** 不设限：任意非 null 武器类型均接受。 */
    static WeaponRestriction any() {
        return AnyRestriction.INSTANCE;
    }

    /**
     * 限定枪型（保序、去重）。
     *
     * @throws IllegalArgumentException 参数为空或含 {@code null}
     */
    static WeaponRestriction gunTypes(String... types) {
        if (types == null || types.length == 0) {
            throw new IllegalArgumentException("gunTypes 不能为空");
        }
        Set<String> set = new LinkedHashSet<>();
        for (String type : types) {
            if (type == null) {
                throw new IllegalArgumentException("gunTypes 不能包含 null");
            }
            set.add(type);
        }
        return new GunTypesRestriction(set);
    }

    /**
     * 限定枪型（复制为保序不可变集合，不保留调用方引用）。
     *
     * @throws IllegalArgumentException 集合为空或含 {@code null}
     */
    static WeaponRestriction gunTypes(Set<String> types) {
        if (types == null || types.isEmpty()) {
            throw new IllegalArgumentException("gunTypes 不能为空");
        }
        Set<String> set = new LinkedHashSet<>();
        for (String type : types) {
            if (type == null) {
                throw new IllegalArgumentException("gunTypes 不能包含 null");
            }
            set.add(type);
        }
        return new GunTypesRestriction(set);
    }

    /** 仅近战武器。 */
    static WeaponRestriction meleeOnly() {
        return MeleeRestriction.INSTANCE;
    }

    /** 仅弓/弩类远程武器（不含 TACZ 枪械与近战）。 */
    static WeaponRestriction bowOnly() {
        return BowRestriction.INSTANCE;
    }

    /** 仅接受已归类为枪械且枪型已规范化的武器（不接受弓弩/近战/其他装备/未知枪型，与 isHoldingAnyGun 同口径）。 */
    static WeaponRestriction gunOnly() {
        return GunOnlyRestriction.INSTANCE;
    }

    /** 仅适配器接管的任意装备（不含枪械/弓弩/近战）。 */
    static WeaponRestriction equipmentOnly() {
        return EquipmentRestriction.INSTANCE;
    }

    /** 不设限。 */
    final class AnyRestriction implements WeaponRestriction {
        static final AnyRestriction INSTANCE = new AnyRestriction();

        private AnyRestriction() {
        }

        @Override
        public boolean accepts(@Nullable WeaponKind kind) {
            return kind != null;
        }

        @Override
        public boolean isAny() {
            return true;
        }

        @Override
        public String toString() {
            return "WeaponRestriction[any]";
        }
    }

    /** 仅枪械（未知枪型不接受）。 */
    final class GunOnlyRestriction implements WeaponRestriction {
        static final GunOnlyRestriction INSTANCE = new GunOnlyRestriction();

        private GunOnlyRestriction() {
        }

        @Override
        public boolean accepts(@Nullable WeaponKind kind) {
            return kind != null && kind.isGun() && kind.gunType() != null;
        }

        @Override
        public boolean isGunOnly() {
            return true;
        }

        @Override
        public String toString() {
            return "WeaponRestriction[gunOnly]";
        }
    }

    /** 仅适配器通用装备。 */
    final class EquipmentRestriction implements WeaponRestriction {
        static final EquipmentRestriction INSTANCE = new EquipmentRestriction();

        private EquipmentRestriction() {
        }

        @Override
        public boolean accepts(@Nullable WeaponKind kind) {
            return kind != null && kind.isEquipment();
        }

        @Override
        public boolean isEquipmentOnly() {
            return true;
        }

        @Override
        public String toString() {
            return "WeaponRestriction[equipment]";
        }
    }

    /** 仅近战。 */
    final class MeleeRestriction implements WeaponRestriction {
        static final MeleeRestriction INSTANCE = new MeleeRestriction();

        private MeleeRestriction() {
        }

        @Override
        public boolean accepts(@Nullable WeaponKind kind) {
            return kind != null && kind.isMelee();
        }

        @Override
        public boolean isMeleeOnly() {
            return true;
        }

        @Override
        public String toString() {
            return "WeaponRestriction[melee]";
        }
    }

    /** 仅弓/弩。 */
    final class BowRestriction implements WeaponRestriction {
        static final BowRestriction INSTANCE = new BowRestriction();

        private BowRestriction() {
        }

        @Override
        public boolean accepts(@Nullable WeaponKind kind) {
            return kind != null && kind.isBow();
        }

        @Override
        public boolean isBowOnly() {
            return true;
        }

        @Override
        public String toString() {
            return "WeaponRestriction[bow]";
        }
    }

    /** 限定枪型集合（fail closed）。 */
    final class GunTypesRestriction implements WeaponRestriction {
        private final Set<String> types;
        private final List<String> ordered;

        GunTypesRestriction(Set<String> types) {
            LinkedHashSet<String> copy = new LinkedHashSet<>(types);
            this.types = Collections.unmodifiableSet(copy);
            this.ordered = List.copyOf(copy);
        }

        @Override
        public boolean accepts(@Nullable WeaponKind kind) {
            return kind != null && kind.isGun() && kind.gunType() != null && this.types.contains(kind.gunType());
        }

        @Override
        public List<String> gunTypes() {
            return this.ordered;
        }

        @Override
        public String toString() {
            return "WeaponRestriction[gunTypes=" + this.ordered + "]";
        }
    }
}
