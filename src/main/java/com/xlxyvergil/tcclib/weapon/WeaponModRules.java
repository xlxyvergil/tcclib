package com.xlxyvergil.tcclib.weapon;

import com.xlxyvergil.tcclib.weapon.api.WeaponRestriction;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 改装件扩展规则注册表：武器类型准入（按变体 id）与变体允许的槽组（按变体 id）。
 *
 * <p>核心库不内置任何内容变体表；扩展在自己的入口用 {@link #registerRestrictionResolver} /
 * {@link #registerSlotGroupResolver} 注册解析器（带显式优先级，数字越小越先询问）。
 * 未命中时限制回退为「通用」、槽组回退为 {@code tcclib:normal}。</p>
 */
public final class WeaponModRules {

    /** 按变体 id 返回武器类型准入限制；返回 {@code null} 表示本解析器不负责该变体。 */
    @FunctionalInterface
    public interface RestrictionResolver {
        @Nullable
        WeaponRestriction restrictionFor(String variantId);
    }

    /** 按变体 id 返回允许的槽组 id 集合；返回 {@code null} 或空集合表示本解析器不负责该变体。 */
    @FunctionalInterface
    public interface SlotGroupResolver {
        @Nullable
        Set<ResourceLocation> slotGroupsFor(String variantId);
    }

    private record Entry<T>(int priority, T resolver) {
    }

    private static final List<Entry<RestrictionResolver>> RESTRICTIONS = new CopyOnWriteArrayList<>();
    private static final List<Entry<SlotGroupResolver>> SLOT_GROUPS = new CopyOnWriteArrayList<>();
    private static volatile List<Entry<RestrictionResolver>> restrictionCache = List.of();
    private static volatile List<Entry<SlotGroupResolver>> slotGroupCache = List.of();

    private WeaponModRules() {
    }

    public static void registerRestrictionResolver(int priority, RestrictionResolver resolver) {
        RESTRICTIONS.add(new Entry<>(priority, resolver));
        List<Entry<RestrictionResolver>> copy = new ArrayList<>(RESTRICTIONS);
        copy.sort(Comparator.comparingInt(Entry::priority));
        restrictionCache = List.copyOf(copy);
    }

    public static void registerSlotGroupResolver(int priority, SlotGroupResolver resolver) {
        SLOT_GROUPS.add(new Entry<>(priority, resolver));
        List<Entry<SlotGroupResolver>> copy = new ArrayList<>(SLOT_GROUPS);
        copy.sort(Comparator.comparingInt(Entry::priority));
        slotGroupCache = List.copyOf(copy);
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

    /** 该变体允许的槽组 id 集合；无解析器认领时回退普通槽组。 */
    public static Set<ResourceLocation> slotGroupsFor(@Nullable String variantId) {
        if (variantId != null) {
            for (Entry<SlotGroupResolver> entry : slotGroupCache) {
                Set<ResourceLocation> groups;
                try {
                    groups = entry.resolver().slotGroupsFor(variantId);
                } catch (RuntimeException ignored) {
                    groups = null;
                }
                if (groups != null && !groups.isEmpty()) {
                    return Set.copyOf(groups);
                }
            }
        }
        return Set.of(WeaponModSlots.NORMAL_ID);
    }
}
