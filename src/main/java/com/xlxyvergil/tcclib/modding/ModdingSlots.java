package com.xlxyvergil.tcclib.modding;

import com.xlxyvergil.tcclib.weapon.WeaponModSlotGroup;
import com.xlxyvergil.tcclib.weapon.WeaponModSlots;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 通用卡槽框架的有序槽组注册表与 TCCLib 动态槽组注册表之间的桥。
 *
 * <p>前三个角色槽组固定：{@code ROLE_NORMAL}（默认 {@code tcclib:normal}，计入容量）、
 * {@code ROLE_SPECIAL}（默认 {@code tcclib:special}，计入容量）、{@code ROLE_ARCANE}（默认
 * {@code tcclib:arcane}，不计入容量）。接入模组可在数据包加载前：</p>
 * <ul>
 *   <li>用 {@link #configureRole(int, ResourceLocation, boolean)} 改写三个角色槽组的 id 或计费开关；</li>
 *   <li>用 {@link #registerGroup(ResourceLocation, boolean)} 追加任意数量的额外槽组（第 4、第 5…行），
 *       它们同样进入 {@link WeaponModdingState} 的极性矩阵、{@code tcclib_modding_state} 的 NBT 编解码与容量汇总；
 *       每个额外槽组由所属模组在 common 构造期通过 {@link WeaponModSlots#register} 代码注册实际格数与视觉定义，
 *       并由某个面板模块认领绘制（槽组不再从数据包读取）。</li>
 * </ul>
 * <p>全局 ordinal 永远由 {@link WeaponModSlots#ordinalOf(ResourceLocation, int)} 解析，不写死数字。</p>
 */
public final class ModdingSlots {

    /** 普通改装槽角色（计入容量）。 */
    public static final int ROLE_NORMAL = 0;
    /** 特殊功能槽角色（默认计入容量）。 */
    public static final int ROLE_SPECIAL = 1;
    /** 赋能槽角色（默认不计入容量、不可极化）。 */
    public static final int ROLE_ARCANE = 2;
    /** 固定角色数量；槽组总数可经 {@link #registerGroup} 增长。 */
    public static final int ROLE_COUNT = 3;

    private static final String DEFAULT_NORMAL = "tcclib:normal";
    private static final String DEFAULT_SPECIAL = "tcclib:special";
    private static final String DEFAULT_ARCANE = "tcclib:arcane";

    private static final class Group {
        final ResourceLocation id;
        boolean counted;

        Group(ResourceLocation id, boolean counted) {
            this.id = id;
            this.counted = counted;
        }
    }

    private static final List<Group> GROUPS = new ArrayList<>();

    static {
        resetDefaults();
    }

    private ModdingSlots() {
    }

    private static ResourceLocation parseId(String id) {
        ResourceLocation parsed = ResourceLocation.tryParse(id);
        if (parsed == null) {
            throw new IllegalStateException("Invalid tcclib modding group id constant: " + id);
        }
        return parsed;
    }

    /** 恢复默认三个角色槽组（normal/special 计费、arcane 不计费），并移除所有额外槽组。 */
    public static void resetDefaults() {
        GROUPS.clear();
        GROUPS.add(new Group(parseId(DEFAULT_NORMAL), true));
        GROUPS.add(new Group(parseId(DEFAULT_SPECIAL), true));
        GROUPS.add(new Group(parseId(DEFAULT_ARCANE), false));
    }

    /** 改写某角色（0..2）的槽组 id 与是否计入容量（构造期、数据包加载前调用）。 */
    public static void configureRole(int role, ResourceLocation id, boolean counted) {
        if (role < 0 || role >= ROLE_COUNT) {
            throw new IllegalArgumentException("unknown modding slot role: " + role);
        }
        if (id == null) {
            throw new IllegalArgumentException("modding slot group id cannot be null");
        }
        if (find(id) >= 0 && find(id) != role) {
            throw new IllegalArgumentException("modding slot group id already registered: " + id);
        }
        GROUPS.set(role, new Group(id, counted));
    }

    /** 设置某角色是否计入容量。 */
    public static void setCounted(int role, boolean counted) {
        if (role < 0 || role >= ROLE_COUNT) {
            throw new IllegalArgumentException("unknown modding slot role: " + role);
        }
        GROUPS.get(role).counted = counted;
    }

    /**
     * 追加一个额外槽组（第 4 行起）；同 id 已存在时幂等返回既有下标（不改变其计费开关）。
     *
     * @return 该槽组在状态矩阵中的行下标
     */
    public static int registerGroup(ResourceLocation id, boolean counted) {
        if (id == null) {
            throw new IllegalArgumentException("modding slot group id cannot be null");
        }
        int existing = find(id);
        if (existing >= 0) {
            return existing;
        }
        GROUPS.add(new Group(id, counted));
        return GROUPS.size() - 1;
    }

    private static int find(ResourceLocation id) {
        for (int i = 0; i < GROUPS.size(); i++) {
            if (GROUPS.get(i).id.equals(id)) {
                return i;
            }
        }
        return -1;
    }

    /** 当前槽组总数（至少为 3）。 */
    public static int groupCount() {
        return GROUPS.size();
    }

    /** 状态组下标 → 槽组 id；越界返回 {@code null}。 */
    @Nullable
    public static ResourceLocation idOf(int groupIndex) {
        return groupIndex >= 0 && groupIndex < GROUPS.size() ? GROUPS.get(groupIndex).id : null;
    }

    /** 已知组 id → 组下标；未知/第三方组或 {@code null} 返回 -1。 */
    public static int groupIndex(@Nullable ResourceLocation groupId) {
        if (groupId == null) {
            return -1;
        }
        return find(groupId);
    }

    /** 是否为框架管理的槽组之一。 */
    public static boolean isKnownGroup(@Nullable ResourceLocation groupId) {
        return groupIndex(groupId) >= 0;
    }

    /** 该槽组是否计入容量（按注册时的计费开关）。 */
    public static boolean isCountedGroup(@Nullable ResourceLocation groupId) {
        int index = groupIndex(groupId);
        return index >= 0 && GROUPS.get(index).counted;
    }

    /** 某下标槽组是否计入容量。 */
    public static boolean isCountedRole(int role) {
        return role >= 0 && role < GROUPS.size() && GROUPS.get(role).counted;
    }

    /** 当前所有已注册槽组的格数（顺序即状态行下标；未在数据包注册的为 0）。 */
    public static int[] registeredCounts() {
        int[] counts = new int[GROUPS.size()];
        for (int i = 0; i < GROUPS.size(); i++) {
            WeaponModSlotGroup group = WeaponModSlots.get(GROUPS.get(i).id);
            counts[i] = group == null ? 0 : Math.max(0, group.count());
        }
        return counts;
    }

    /** 某槽组下标当前已注册的格数；越界或未注册返回 0。 */
    public static int registeredCount(int role) {
        if (role < 0 || role >= GROUPS.size()) {
            return 0;
        }
        WeaponModSlotGroup group = WeaponModSlots.get(GROUPS.get(role).id);
        return group == null ? 0 : Math.max(0, group.count());
    }

    /**
     * 解析目标槽的全局 ordinal：组必须是已注册槽组且 index 在 {@code 0..count-1}；否则返回 -1。
     */
    public static int ordinalOf(@Nullable ResourceLocation groupId, int index) {
        if (groupId == null || index < 0) {
            return -1;
        }
        WeaponModSlotGroup group = WeaponModSlots.get(groupId);
        if (group == null || index >= group.count()) {
            return -1;
        }
        int ordinal = WeaponModSlots.ordinalOf(groupId, index);
        return ordinal >= 0 && ordinal < WeaponModSlots.totalSlots() ? ordinal : -1;
    }

    /** 全局 ordinal 所属槽组的稳定 id 字符串；越界返回 {@code null}。 */
    @Nullable
    public static String groupIdOfOrdinal(int ordinal) {
        WeaponModSlotGroup group = WeaponModSlots.groupOfOrdinal(ordinal);
        return group == null ? null : group.id().toString();
    }

    /**
     * 读取某全局 ordinal 槽位当前极性（依据已注册槽组行下标映射到状态；损坏态/越界/未知组返回 none）。
     */
    public static ModdingPolarity slotPolarity(@Nullable WeaponModdingState state, int ordinal) {
        if (state == null || !state.isValid()) {
            return ModdingPolarity.NONE;
        }
        WeaponModSlotGroup group = WeaponModSlots.groupOfOrdinal(ordinal);
        if (group == null) {
            return ModdingPolarity.NONE;
        }
        int groupIndex = groupIndex(group.id());
        if (groupIndex < 0) {
            return ModdingPolarity.NONE;
        }
        return state.polarity(groupIndex, WeaponModSlots.indexInGroup(ordinal));
    }
}
