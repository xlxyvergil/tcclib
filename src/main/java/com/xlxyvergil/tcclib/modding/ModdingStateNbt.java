package com.xlxyvergil.tcclib.modding;

import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Set;

/**
 * 装备根 NBT {@code tcclib_modding_state} 的编解码与清洗（带未知/截断数据保留）。
 *
 * <pre>
 * tcclib_modding_state: {                 // Compound，与 tcclib_mods 完全独立
 *   version: 1 (int)
 *   catalyzed: 1b                          // 0/1；永久保留，不随空卡清除
 *   polarities: {                          // Compound；全空可省略
 *     "tcclib:normal": ["madurai","none", ...],   // ListTag&lt;String&gt;，长度 = 该组 count（或更长，超出部分由旧数据保留）
 *     "tcclib:special": ["naramon"],
 *     "tcclib:arcane": ["none"],
 *     "<ns>:<extra>": [...]                // 经 ModdingSlots.registerGroup 追加的额外槽组
 *   }
 * }
 * </pre>
 *
 * <ul>
 *   <li>缺失键 = 合法初始状态（未催化、全空）；只读路径绝不创建/改写任何 NBT；新物品的空标签（{@code getTag()==null}）
 *       经 {@link ItemNbtHelper} 安全归一为空 Compound，不会 NPE。</li>
 *   <li>键存在但非 Compound、{@code version} 缺失/非 int/不等于 1 = 只读损坏态：呈现默认值，所有写入被拒绝，绝不覆盖。</li>
 *   <li>读取规范化：遍历当前已注册的槽组 id（动态），只读取每组 {@code 0..min(数组长度, 当前 count)-1}；未知组/超出当前
 *       count 的条目不影响当前状态视图。</li>
 *   <li><b>安全保留：</b>写入时以旧状态标签为基底（保留其中未知的顶层键），对 {@code polarities}：
 *       未被当前状态管理的组（例如提供它的模组暂时卸载）原样深拷贝保留；对受管组，{@code 0..count-1} 由新状态写回，
 *       旧列表中下标 {@code >= count} 的条目（例如数据包缩小槽位数后被截断的极性）原样追加保留在原下标位置——
 *       即使新状态在该组全为 none，也会写出 count 个 {@code "none"} 以便旧条目仍在原下标。这样槽位数据包恢复后，
 *       被截断的旧极性可以原样读回。</li>
 *   <li>损坏态/未知版本绝不被保留逻辑掩盖：已有状态标签不是合法的 version=1 Compound 时写入直接返回 false 且不触碰根标签。</li>
 *   <li>{@link #writeInto(CompoundTag, WeaponModdingState)} 是纯 NBT 根操作（便于测试）；{@link #write(ItemStack, WeaponModdingState)}
 *       只负责经 {@link ItemNbtHelper} 取根标签、调用它并写回，不修改原栈以外的任何数据。</li>
 * </ul>
 */
public final class ModdingStateNbt {

    /** 装备根 NBT 键名。 */
    public static final String KEY = "tcclib_modding_state";
    /** 当前唯一受支持的状态格式版本。 */
    public static final int VERSION = 1;
    public static final String TAG_VERSION = "version";
    public static final String TAG_CATALYZED = "catalyzed";
    public static final String TAG_POLARITIES = "polarities";

    private ModdingStateNbt() {
    }

    // ------------------------------------------------------------------ 读取（永不修改 NBT）

    /** 纯根标签查询：根为 null 或没有状态键时返回 false（空 NBT 安全）。 */
    public static boolean hasStateKey(@Nullable CompoundTag root) {
        return root != null && root.contains(KEY);
    }

    /** 装备根上是否存在 {@code tcclib_modding_state} 键（新物品空标签返回 false，不 NPE）。 */
    public static boolean hasStateKey(@Nullable ItemStack weapon) {
        if (weapon == null || weapon.isEmpty()) {
            return false;
        }
        return hasStateKey(ItemNbtHelper.getTag(weapon));
    }

    /** 用当前已注册槽组格数读取装备状态；缺失键/空物品/空 NBT = 合法初始状态，只读不创建键。 */
    public static WeaponModdingState read(@Nullable ItemStack weapon) {
        return read(weapon, ModdingSlots.registeredCounts());
    }

    /** 按显式格数读取装备状态（离线校验/解码用；不访问注册表；额外槽组按 0 格处理）。 */
    public static WeaponModdingState read(@Nullable ItemStack weapon, int normalCount, int specialCount, int arcaneCount) {
        return read(weapon, expandLegacyCounts(normalCount, specialCount, arcaneCount));
    }

    /** 按动态槽组行数读取装备状态。 */
    public static WeaponModdingState read(@Nullable ItemStack weapon, int[] rawCounts) {
        int[] counts = normalizeCounts(rawCounts);
        if (weapon == null || weapon.isEmpty()) {
            return WeaponModdingState.emptyCounts(counts);
        }
        return fromRootTag(ItemNbtHelper.getTag(weapon), counts);
    }

    private static int[] expandLegacyCounts(int normalCount, int specialCount, int arcaneCount) {
        int[] counts = new int[ModdingSlots.groupCount()];
        if (counts.length > 0) counts[0] = normalCount;
        if (counts.length > 1) counts[1] = specialCount;
        if (counts.length > 2) counts[2] = arcaneCount;
        return counts;
    }

    private static int[] normalizeCounts(int[] rawCounts) {
        int[] counts = new int[ModdingSlots.groupCount()];
        int supplied = rawCounts == null ? 0 : Math.min(rawCounts.length, counts.length);
        for (int i = 0; i < supplied; i++) {
            counts[i] = Math.max(0, rawCounts[i]);
        }
        return counts;
    }

    /** 从装备根 Compound 按显式三组格数解码（离线/旧调用用）。 */
    public static WeaponModdingState fromRootTag(@Nullable CompoundTag root,
                                                 int normalCount, int specialCount, int arcaneCount) {
        return fromRootTag(root, expandLegacyCounts(normalCount, specialCount, arcaneCount));
    }

    /**
     * 从装备根 Compound 解码（{@code root == null} 等价于缺失键）。只读，绝不修改 {@code root}。
     */
    public static WeaponModdingState fromRootTag(@Nullable CompoundTag root, int[] rawCounts) {
        int[] counts = normalizeCounts(rawCounts);
        if (root == null) {
            return WeaponModdingState.emptyCounts(counts);
        }
        Tag raw = root.get(KEY);
        if (raw == null) {
            return WeaponModdingState.emptyCounts(counts);
        }
        if (!(raw instanceof CompoundTag stateTag)) {
            return WeaponModdingState.damagedCounts(counts);
        }
        if (!isCurrentVersion(stateTag)) {
            return WeaponModdingState.damagedCounts(counts);
        }
        boolean catalyzed = stateTag.getBoolean(TAG_CATALYZED);
        ModdingPolarity[][] rows = new ModdingPolarity[counts.length][];
        for (int group = 0; group < counts.length; group++) {
            rows[group] = new ModdingPolarity[counts[group]];
            java.util.Arrays.fill(rows[group], ModdingPolarity.NONE);
        }
        Tag polaritiesRaw = stateTag.get(TAG_POLARITIES);
        if (polaritiesRaw instanceof CompoundTag polaritiesTag) {
            for (int group = 0; group < counts.length; group++) {
                String groupId = WeaponModdingState.groupId(group);
                if (groupId == null) {
                    continue;
                }
                Tag groupRaw = polaritiesTag.get(groupId);
                if (!(groupRaw instanceof ListTag list)) {
                    continue;
                }
                int limit = Math.min(list.size(), counts[group]);
                for (int i = 0; i < limit; i++) {
                    Tag element = list.get(i);
                    if (!(element instanceof StringTag text)) {
                        continue;
                    }
                    ModdingPolarity polarity = ModdingPolarity.byId(text.getAsString());
                    if (polarity != null) {
                        rows[group][i] = polarity;
                    }
                }
            }
        }
        return WeaponModdingState.of(true, catalyzed, rows);
    }

    /** 装备当前卡槽状态是否合法（缺失键/空 NBT 视为合法初始状态；损坏/未知版本为 false）。 */
    public static boolean isValid(@Nullable ItemStack weapon) {
        return read(weapon).isValid();
    }

    private static boolean isCurrentVersion(@Nullable CompoundTag stateTag) {
        return stateTag != null && stateTag.contains(TAG_VERSION, Tag.TAG_INT)
                && stateTag.getInt(TAG_VERSION) == VERSION;
    }

    private static boolean isValidStateTag(@Nullable Tag raw) {
        return raw instanceof CompoundTag stateTag && isCurrentVersion(stateTag);
    }

    // ------------------------------------------------------------------ 编码 / 写入（仅服务端事务）

    /**
     * 把合法状态编码为独立 Compound（不含根键名，不保留任何旧数据）。损坏态或 {@code null} 返回 {@code null}。
     */
    @Nullable
    public static CompoundTag encode(@Nullable WeaponModdingState state) {
        return encode(state, null);
    }

    /**
     * 把合法状态编码为 Compound，并安全保留旧状态标签中未被当前状态管理的数据：
     * 未知顶层键、未知槽组（原样深拷贝）、受管组中下标 {@code >= state.count(group)} 的旧条目（原样追加在原下标）。
     * {@code existingStateTag} 必须为 null 或合法的当前版本状态 Compound；否则视为损坏态返回 {@code null}。
     */
    @Nullable
    public static CompoundTag encode(@Nullable WeaponModdingState state, @Nullable CompoundTag existingStateTag) {
        if (state == null || !state.isValid()) {
            return null;
        }
        if (existingStateTag != null && !isCurrentVersion(existingStateTag)) {
            return null;
        }
        CompoundTag tag = existingStateTag == null ? new CompoundTag() : existingStateTag.copy();
        tag.putInt(TAG_VERSION, VERSION);
        tag.putBoolean(TAG_CATALYZED, state.isCatalyzed());

        CompoundTag oldPolarities = existingStateTag != null
                && existingStateTag.get(TAG_POLARITIES) instanceof CompoundTag existing ? existing : null;
        CompoundTag newPolarities = new CompoundTag();
        Set<String> managedIds = new HashSet<>();
        int groups = ModdingSlots.groupCount();
        for (int group = 0; group < groups; group++) {
            String groupId = WeaponModdingState.groupId(group);
            if (groupId == null) {
                continue;
            }
            managedIds.add(groupId);
            int count = state.count(group);
            ListTag oldList = oldPolarities != null && oldPolarities.get(groupId) instanceof ListTag list ? list : null;
            ListTag merged = new ListTag();
            boolean anyManaged = false;
            for (int i = 0; i < count; i++) {
                ModdingPolarity polarity = state.polarity(group, i);
                merged.add(StringTag.valueOf(polarity.id()));
                if (!polarity.isNone()) {
                    anyManaged = true;
                }
            }
            // 旧列表中超出当前 count 的条目：保持原下标，原样保留（可能是被缩掉的槽位极性或未知/垃圾 Tag）
            boolean hasOverflow = oldList != null && oldList.size() > count;
            if (hasOverflow) {
                for (int i = count; i < oldList.size(); i++) {
                    Tag element = oldList.get(i);
                    Tag copy = element == null ? StringTag.valueOf(ModdingPolarity.NONE.id()) : element.copy();
                    try {
                        if (!merged.add(copy)) {
                            return null;
                        }
                    } catch (UnsupportedOperationException incompatibleType) {
                        // ListTag 是强类型同质列表：旧受管组若是 List<IntTag> 等异型溢出尾项，无法与原样保留的
                        // 新 StringTag 序列合并；fail-closed 拒绝写入（返回 null），绝不静默丢弃原始数据。
                        return null;
                    }
                }
            }
            if (anyManaged || hasOverflow) {
                newPolarities.put(groupId, merged);
            }
        }
        // 未被当前状态管理的槽组（模组暂时卸载/未知命名空间）：原样深拷贝保留，不解释、不丢弃
        if (oldPolarities != null) {
            for (String key : oldPolarities.getAllKeys()) {
                if (managedIds.contains(key)) {
                    continue;
                }
                Tag value = oldPolarities.get(key);
                if (value != null) {
                    newPolarities.put(key, value.copy());
                }
            }
        }
        if (!newPolarities.isEmpty()) {
            tag.put(TAG_POLARITIES, newPolarities);
        } else {
            tag.remove(TAG_POLARITIES);
        }
        return tag;
    }

    /**
     * 纯 NBT 根写入：验证根上已有状态（缺失/合法 version=1 才可写；损坏或未知版本拒绝且不修改 {@code root}），
     * 合并保留未管理数据后只替换 {@code tcclib_modding_state} 键。
     *
     * @return 是否成功写入
     */
    public static boolean writeInto(@Nullable CompoundTag root, @Nullable WeaponModdingState state) {
        if (root == null || state == null || !state.isValid()) {
            return false;
        }
        Tag existingRaw = root.get(KEY);
        if (existingRaw != null && !isValidStateTag(existingRaw)) {
            return false; // 损坏/未知版本：绝不覆盖、绝不借保留逻辑掩盖
        }
        CompoundTag existingState = existingRaw == null ? null : (CompoundTag) existingRaw;
        CompoundTag encoded = encode(state, existingState);
        if (encoded == null) {
            return false;
        }
        root.put(KEY, encoded);
        return true;
    }

    /**
     * 把合法状态写入装备根键 {@code tcclib_modding_state}：只替换这一个键，保留其它一切键；
     * 新物品无自定义 NBT（空标签/null）时安全创建。拒绝条件（返回 false 且不触碰 NBT）：物品为空、
     * 状态为 null/损坏态、或已有的状态键是只读损坏/未知版本态。
     */
    public static boolean write(@Nullable ItemStack weapon, @Nullable WeaponModdingState state) {
        if (weapon == null || weapon.isEmpty() || state == null || !state.isValid()) {
            return false;
        }
        CompoundTag root = ItemNbtHelper.getTag(weapon);
        if (!writeInto(root, state)) {
            return false;
        }
        ItemNbtHelper.setTag(weapon, root);
        return true;
    }
}
