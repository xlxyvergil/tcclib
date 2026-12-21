package com.xlxyvergil.tcclib.weapon;

import com.xlxyvergil.tcclib.weapon.api.WeaponRestriction;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 改装件武器类型准入规则注册表（按变体 id）。
 *
 * <p>扩展在入口用 {@link #registerRestrictionResolver} 注册解析器（显式优先级，数字越小越先询问），
 * 未命中回退为「通用」。槽位归属不在此处：唯一来源是变体数据包的 {@code slotGroups}，
 * 槽位定义唯一来源是 {@code data/<ns>/weapon_mod_slots/} 数据包。</p>
 */
public final class WeaponModRules {

    /** 按变体 id 返回武器类型准入限制；返回 {@code null} 表示本解析器不负责该变体。 */
    @FunctionalInterface
    public interface RestrictionResolver {
        @Nullable
        WeaponRestriction restrictionFor(String variantId);
    }

    private record Entry<T>(int priority, T resolver) {
    }

    private static final List<Entry<RestrictionResolver>> RESTRICTIONS = new CopyOnWriteArrayList<>();
    private static volatile List<Entry<RestrictionResolver>> restrictionCache = List.of();

    private WeaponModRules() {
    }

    public static void registerRestrictionResolver(int priority, RestrictionResolver resolver) {
        RESTRICTIONS.add(new Entry<>(priority, resolver));
        List<Entry<RestrictionResolver>> copy = new ArrayList<>(RESTRICTIONS);
        copy.sort(Comparator.comparingInt(Entry::priority));
        restrictionCache = List.copyOf(copy);
    }

    /** 该变体的武器类型准入限制；无解析器认领时回退通用。 */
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
