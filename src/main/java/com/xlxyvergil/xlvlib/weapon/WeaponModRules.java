package com.xlxyvergil.xlvlib.weapon;

import com.xlxyvergil.xlvlib.weapon.api.WeaponRestriction;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 改装件武器类型准入规则注册表（按完整变体 id 解析，带命名空间隔离）。
 *
 * <p>推荐入口 {@link #registerIdRestrictionResolver(int, IdRestrictionResolver)} 或
 * {@link #registerNamespacedRestrictionResolver(int, String, RestrictionResolver)}：解析器看到完整
 * {@link ResourceLocation}（{@code namespace:path}），只对自己命名空间的变体返回规则。这样即使第三方或库自带卡牌
 * （如 {@code other:condition_overload}、{@code xlvlib:riven_general}）与 XLCC 的卡同名，也不会被其他模组的规则劫持。</p>
 *
 * <p>旧的 {@link #registerRestrictionResolver(int, RestrictionResolver)} 仅接受裸 path，保留为兼容入口；
 * 它不再参与 {@link #restrictionForId(ResourceLocation)} 的带命名空间解析，只由显式覆写 path 方法的自定义物品
 * （例如 XLVB 的 {@code XlBoundCurioItem}）或旧调用方 {@link #restrictionFor(String)} 使用。
 * 未命中任何解析器时返回 {@code null}（id 查询）/{@link WeaponRestriction#any()}（旧 path 查询）。</p>
 */
public final class WeaponModRules {

    /** 旧式按裸 path 解析（不带命名空间；只用于自定义物品显式覆写或旧调用方）。 */
    @FunctionalInterface
    public interface RestrictionResolver {
        @Nullable
        WeaponRestriction restrictionFor(String variantId);
    }

    /** 按完整变体 id（命名空间 + path）解析；返回 {@code null} 表示本解析器不负责该变体。 */
    @FunctionalInterface
    public interface IdRestrictionResolver {
        @Nullable
        WeaponRestriction restrictionFor(ResourceLocation definitionId);
    }

    private record Entry<T>(int priority, T resolver) {
    }

    private static final List<Entry<RestrictionResolver>> RESTRICTIONS = new CopyOnWriteArrayList<>();
    private static volatile List<Entry<RestrictionResolver>> restrictionCache = List.of();
    private static final List<Entry<IdRestrictionResolver>> ID_RESTRICTIONS = new CopyOnWriteArrayList<>();
    private static volatile List<Entry<IdRestrictionResolver>> idRestrictionCache = List.of();

    private WeaponModRules() {
    }

    /** 旧式注册（裸 path，不做命名空间过滤）；新代码应使用命名空间隔离的注册入口。 */
    public static void registerRestrictionResolver(int priority, RestrictionResolver resolver) {
        RESTRICTIONS.add(new Entry<>(priority, resolver));
        List<Entry<RestrictionResolver>> copy = new ArrayList<>(RESTRICTIONS);
        copy.sort(Comparator.comparingInt(Entry::priority));
        restrictionCache = List.copyOf(copy);
    }

    /** 注册按完整变体 id 查询的规则解析器（数字越小越先询问）。 */
    public static void registerIdRestrictionResolver(int priority, IdRestrictionResolver resolver) {
        if (resolver == null) {
            throw new IllegalArgumentException("restriction resolver cannot be null");
        }
        ID_RESTRICTIONS.add(new Entry<>(priority, resolver));
        List<Entry<IdRestrictionResolver>> copy = new ArrayList<>(ID_RESTRICTIONS);
        copy.sort(Comparator.comparingInt(Entry::priority));
        idRestrictionCache = List.copyOf(copy);
    }

    /**
     * 注册仅对自己的命名空间生效的履则解析器：解析器仍按 path 查询，但只有变体定义属于 {@code namespace}
     * 时才会被调用；其他命名空间的同名变体直接跳过（视为未命中）。
     */
    public static void registerNamespacedRestrictionResolver(int priority, String namespace, RestrictionResolver resolver) {
        if (namespace == null || namespace.isEmpty() || resolver == null) {
            throw new IllegalArgumentException("namespace and resolver cannot be null/empty");
        }
        registerIdRestrictionResolver(priority, definitionId -> {
            if (definitionId == null || !namespace.equals(definitionId.getNamespace())) {
                return null;
            }
            return resolver.restrictionFor(definitionId.getPath());
        });
    }

    /**
     * 按完整变体 id 查询武器类型准入限制。
     *
     * @return 命中的规则；没有任何命名空间隔离解析器认领时返回 {@code null}（调用方回退自己的 path 覆写或通用）
     */
    @Nullable
    public static WeaponRestriction restrictionForId(@Nullable ResourceLocation definitionId) {
        if (definitionId == null) {
            return null;
        }
        for (Entry<IdRestrictionResolver> entry : idRestrictionCache) {
            WeaponRestriction r;
            try {
                r = entry.resolver().restrictionFor(definitionId);
            } catch (RuntimeException ignored) {
                r = null;
            }
            if (r != null) {
                return r;
            }
        }
        return null;
    }

    /** 旧式按裸 path 查询；无解析器认领时回退通用。仅供显式 path 覆写或旧调用方使用，不用于跨命名空间解析。 */
    public static WeaponRestriction restrictionFor(@Nullable String variantId) {
        if (variantId == null) {
            return WeaponRestriction.any();
        }
        for (Entry<RestrictionResolver> entry : restrictionCache) {
            WeaponRestriction r;
            try {
                r = entry.resolver().restrictionFor(variantId);
            } catch (RuntimeException ignored) {
                r = null;
            }
            if (r != null) {
                return r;
            }
        }
        return WeaponRestriction.any();
    }
}
