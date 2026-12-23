package com.xlxyvergil.tcclib.workbench.menu;

import com.xlxyvergil.tcclib.weapon.WeaponModSlotGroup;
import com.xlxyvergil.tcclib.weapon.WeaponModSlots;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 菜单打开瞬间的槽组布局快照：按全局 ordinal 记录当时的 {@code (group id, index)}。
 * 用于在会话/菜单容器固定大小不变的前提下，按「组 id + 组内 index」而不是新的全局 ordinal 解释槽位，
 * 并检测数据包重载是否改变了槽组数量或顺序（{@link #isCurrent()}）。纯数据、无 ItemStack 依赖。
 */
public final class ModSlotLayoutSnapshot {

    private record Entry(ResourceLocation group, int index) {
    }

    private final List<Entry> entries;

    private ModSlotLayoutSnapshot(List<Entry> entries) {
        this.entries = List.copyOf(entries);
    }

    /** 捕获当前已注册槽组展开后的完整布局。 */
    public static ModSlotLayoutSnapshot capture() {
        List<Entry> list = new ArrayList<>();
        int total = WeaponModSlots.totalSlots();
        for (int ordinal = 0; ordinal < total; ordinal++) {
            WeaponModSlotGroup group = WeaponModSlots.groupOfOrdinal(ordinal);
            if (group == null) {
                continue;
            }
            list.add(new Entry(group.id(), WeaponModSlots.indexInGroup(ordinal)));
        }
        return new ModSlotLayoutSnapshot(list);
    }

    /** 快照的槽位总数（菜单改装容器固定大小）。 */
    public int slotCount() {
        return this.entries.size();
    }

    /** 当前注册表布局是否仍与快照逐 ordinal 完全一致（组 id 与组内 index 均相同）。 */
    public boolean isCurrent() {
        if (WeaponModSlots.totalSlots() != this.entries.size()) {
            return false;
        }
        for (int ordinal = 0; ordinal < this.entries.size(); ordinal++) {
            WeaponModSlotGroup group = WeaponModSlots.groupOfOrdinal(ordinal);
            Entry expected = this.entries.get(ordinal);
            if (group == null || !group.id().equals(expected.group())
                    || WeaponModSlots.indexInGroup(ordinal) != expected.index()) {
                return false;
            }
        }
        return true;
    }

    @Nullable
    public ResourceLocation groupAt(int ordinal) {
        return ordinal >= 0 && ordinal < this.entries.size() ? this.entries.get(ordinal).group() : null;
    }

    public int indexAt(int ordinal) {
        return ordinal >= 0 && ordinal < this.entries.size() ? this.entries.get(ordinal).index() : -1;
    }
}
