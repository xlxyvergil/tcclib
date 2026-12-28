package com.xlxyvergil.xlvlib.weapon;

import com.mojang.logging.LogUtils;
import com.xlxyvergil.xlvlib.riven.RivenItem;
import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import com.xlxyvergil.xlvlib.weapon.api.InstalledWeaponMod;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModProfile;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 武器 {@code xlvlib_mods} NBT 的编解码与结构校验（0.3.0 起取代旧 {@code xlcc_mods}，不迁移旧数据）。
 *
 * <pre>
 * xlvlib_mods: {
 *   version: 1 (int),
 *   mods: [ { group: "xlvlib:normal" (string), index: 0 (int), stack: &lt;ItemStack.save&gt; }, ... ]
 * }
 * </pre>
 *
 * <p>槽位由已注册的 {@link WeaponModSlotGroup} 决定：按「命名空间槽组 id + 组内下标」保存，
 * 不存全局数字下标。读取/写入时校验组已注册、下标合法、变体允许该槽组；非法条目清洗掉。
 * 同本体互斥跨全部槽组（按物品身份）。</p>
 *
 * <p>{@link #read(ItemStack)} 只做武器类型无关的结构校验：不调用武器兼容性判定、不查 TACZ 索引、
 * 不判枪型/近战。运行期属性/特效只遍历已安装列表，不再判槽组或枪型。</p>
 *
 * <p>1.21.1：自定义 NBT 收在 {@code minecraft:custom_data} 组件（经 {@link ItemNbtHelper} 读写），
 * 物品栈序列化走 {@code ItemStack.save(HolderLookup.Provider)} / {@code ItemStack.parseOptional}。</p>
 */
public final class WeaponMods {

    /** 1.21.1：ItemStack.save / parseOptional 需要 HolderLookup.Provider；模组物品只用内置注册表里的数据组件。 */
    // 懒初始化：纯 NBT 合并/校验（mergeTag/isManagedEntryTag）不需要 Bootstrap 注册表；仅在真正序列化/解析 ItemStack 时触达。
    private static final class BuiltinProvider {
        static final HolderLookup.Provider INSTANCE = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    public static final String KEY = "xlvlib_mods";
    public static final int VERSION = 1;
    public static final String TAG_VERSION = "version";
    public static final String TAG_MODS = "mods";
    public static final String TAG_GROUP = "group";
    public static final String TAG_INDEX = "index";
    public static final String TAG_STACK = "stack";

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Set<String> WARNED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private WeaponMods() {
    }

    /** 当前已注册槽组的改装位总数（动态）。 */
    public static int slotCount() {
        return WeaponModSlots.totalSlots();
    }

    /**
     * 读取结果视图。
     *
     * @param slots    长度为 {@link #slotCount()} 的槽位数组（全局序号，空位为 {@link ItemStack#EMPTY}）；访问器每次返回副本
     * @param writable 是否允许写回（未知/损坏版本为 {@code false}，只读）
     */
    public record ReadView(ItemStack[] slots, boolean writable) {

        public ReadView {
            int count = slotCount();
            if (slots == null || slots.length != count) {
                throw new IllegalArgumentException("slots.length 必须为 " + count);
            }
            ItemStack[] copy = new ItemStack[count];
            for (int i = 0; i < count; i++) {
                copy[i] = slots[i] == null ? ItemStack.EMPTY : slots[i];
            }
            slots = copy;
        }

        /** 返回槽位数组的副本（修改副本不影响本视图）。 */
        @Override
        public ItemStack[] slots() {
            return this.slots.clone();
        }
    }

    private static ReadView emptyView(boolean writable) {
        ItemStack[] slots = new ItemStack[slotCount()];
        java.util.Arrays.fill(slots, ItemStack.EMPTY);
        return new ReadView(slots, writable);
    }

    /** 读取武器上已安装的改装件（结构校验、清洗）。不修改原始 NBT。 */
    public static ReadView read(@Nullable ItemStack weapon) {
        if (weapon == null || weapon.isEmpty() || !hasModsKey(weapon)) {
            return emptyView(true);
        }
        CompoundTag root = ItemNbtHelper.getTag(weapon);
        if (!root.contains(KEY, Tag.TAG_COMPOUND)) {
            return emptyView(false);
        }
        CompoundTag modsTag = root.getCompound(KEY);
        if (!modsTag.contains(TAG_VERSION, Tag.TAG_INT) || modsTag.getInt(TAG_VERSION) != VERSION) {
            return emptyView(false);
        }
        // 损坏结构：mods 存在但不是 ListTag，按只读损坏态处理，避免用清洗结果覆盖原始数据
        if (modsTag.contains(TAG_MODS) && !(modsTag.get(TAG_MODS) instanceof ListTag)) {
            return emptyView(false);
        }

        List<Candidate> candidates = new ArrayList<>();
        Set<Integer> usedOrdinals = new HashSet<>();
        boolean unreadableManaged = false;
        ListTag list = modsTag.getList(TAG_MODS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            boolean managedSlot = false;
            try {
                if (!entry.contains(TAG_GROUP, Tag.TAG_STRING) || !entry.contains(TAG_INDEX, Tag.TAG_INT)) {
                    continue; // 未受管原始条目（缺字段）：由 mergeTag 原样保留，不影响可写性
                }
                ResourceLocation groupId = ResourceLocation.tryParse(entry.getString(TAG_GROUP));
                WeaponModSlotGroup group = WeaponModSlots.get(groupId);
                if (group == null) {
                    continue; // 未注册/暂缺槽组：未受管，原样保留
                }
                int index = entry.getInt(TAG_INDEX);
                if (index < 0 || index >= group.count()) {
                    continue; // 超出当前 count（如缩槽溢出）：未受管，原样保留
                }
                // 到这里该原始条目占据当前受管槽位：任何无法完整解析/校验/重复的情况都让武器只读，
                // 绝不把清洗后的视图写回覆盖这些原始条目（未知变体定义、profile.slotGroups 变化、原始组件扩展等）。
                managedSlot = true;
                int ordinal = WeaponModSlots.ordinalOf(groupId, index);
                if (ordinal < 0 || !usedOrdinals.add(ordinal)) {
                    unreadableManaged = true;
                    continue;
                }
                if (!entry.contains(TAG_STACK, Tag.TAG_COMPOUND)) {
                    unreadableManaged = true;
                    continue;
                }
                CompoundTag stackTag = entry.getCompound(TAG_STACK);
                if (stackTag.isEmpty()) {
                    unreadableManaged = true;
                    continue;
                }
                ItemStack stack = ItemStack.parseOptional(BuiltinProvider.INSTANCE, stackTag);
                if (stack.isEmpty() || stack.getCount() != 1) {
                    unreadableManaged = true;
                    continue;
                }
                if (!(stack.getItem() instanceof WeaponModItem modItem)) {
                    unreadableManaged = true;
                    continue;
                }
                WeaponModProfile profile = modItem.profileOf(stack);
                if (profile == null) {
                    unreadableManaged = true;
                    continue;
                }
                if (!modItem.supportsSlot(profile, groupId, index)) {
                    unreadableManaged = true;
                    continue;
                }
                if (stack.getItem() instanceof RivenItem riven && RivenItem.dataOf(stack) == null) {
                    unreadableManaged = true;
                    continue;
                }
                candidates.add(new Candidate(ordinal, stack));
            } catch (RuntimeException exception) {
                if (managedSlot) {
                    unreadableManaged = true;
                }
                warnOnce("read:" + exception.getClass().getName() + ":" + exception.getMessage(),
                        "xlvlib: 读取武器 xlvlib_mods 条目异常，已跳过该条：{}", exception.toString());
            }
        }

        candidates.sort(Comparator.comparingInt(Candidate::ordinal));
        ItemStack[] slots = new ItemStack[slotCount()];
        java.util.Arrays.fill(slots, ItemStack.EMPTY);
        Set<Item> seenItems = new HashSet<>();
        for (Candidate candidate : candidates) {
            Item item = candidate.stack().getItem();
            if (!seenItems.add(item)) {
                // 同本体互斥（按物品身份，不分变体）：重复的原始受管条目跳过，并使武器保持只读，避免写回时删掉原始数据
                unreadableManaged = true;
                continue;
            }
            slots[candidate.ordinal()] = candidate.stack();
        }
        return new ReadView(slots, !unreadableManaged);
    }

    /** 已安装的有效改装件（按全局序号升序、不可变）；无 {@code xlvlib_mods} 键时 O(1) 返回空表。 */
    public static List<InstalledWeaponMod> readInstalled(@Nullable ItemStack weapon) {
        if (weapon == null || weapon.isEmpty() || !hasModsKey(weapon)) {
            return List.of();
        }
        ReadView view = read(weapon);
        ItemStack[] slots = view.slots();
        List<InstalledWeaponMod> installed = new ArrayList<>();
        for (int i = 0; i < slots.length; i++) {
            if (slots[i].isEmpty()) {
                continue;
            }
            WeaponModSlotGroup group = WeaponModSlots.groupOfOrdinal(i);
            if (group != null) {
                installed.add(new InstalledWeaponMod(group.id(), WeaponModSlots.indexInGroup(i), slots[i]));
            }
        }
        return List.copyOf(installed);
    }

    /** 武器根 tag 是否有 {@code xlvlib_mods} 键（O(1)）。 */
    public static boolean hasModsKey(@Nullable ItemStack weapon) {
        if (weapon == null || weapon.isEmpty()) {
            return false;
        }
        CompoundTag tag = ItemNbtHelper.getTag(weapon);
        return tag.contains(KEY);
    }

    /** 该武器的 {@code xlvlib_mods} 是否可写（无键或 version==1 可写；未知/损坏版本不可写）。 */
    public static boolean isWritable(@Nullable ItemStack weapon) {
        if (weapon == null || weapon.isEmpty()) {
            return false;
        }
        CompoundTag tag = ItemNbtHelper.getTag(weapon);
        if (!tag.contains(KEY)) {
            return true;
        }
        if (!tag.contains(KEY, Tag.TAG_COMPOUND)) {
            return false;
        }
        CompoundTag modsTag = tag.getCompound(KEY);
        if (!modsTag.contains(TAG_VERSION, Tag.TAG_INT) || modsTag.getInt(TAG_VERSION) != VERSION) {
            return false;
        }
        // mods 结构损坏（非 ListTag）时只读，绝不用清洗结果覆盖
        return !modsTag.contains(TAG_MODS) || modsTag.get(TAG_MODS) instanceof ListTag;
    }

    /**
     * 唯一写入口：把全局槽位视图（长度 = {@link #slotCount()}）写回武器根 tag 的 {@code xlvlib_mods}
     * （原地改 {@code weapon} 的 tag，不替换 weapon 对象、不触碰其它键）。全空时移除键；未知版本不覆盖。
     */
    public static boolean writeChecked(ItemStack weapon, ItemStack[] view) {
        if (weapon == null || weapon.isEmpty()) {
            return false;
        }
        // 只读判定包含语义可解析性：存在无法解析/不兼容/重复的受管原始条目时拒绝写入，绝不覆盖原始 NBT
        ReadView existingView = read(weapon);
        if (!existingView.writable()) {
            warnOnce("write-readonly", "xlvlib: 武器 xlvlib_mods 只读（版本未知/损坏或含未解析条目），拒绝写入");
            return false;
        }
        int count = slotCount();
        ListTag list = new ListTag();
        Set<Item> seenItems = new HashSet<>();
        if (view != null) {
            for (int i = 0; i < count && i < view.length; i++) {
                ItemStack stack = view[i];
                if (stack == null || stack.isEmpty() || stack.getCount() != 1) {
                    continue;
                }
                if (!(stack.getItem() instanceof WeaponModItem modItem)) {
                    continue;
                }
                WeaponModProfile profile = modItem.profileOf(stack);
                if (profile == null) {
                    continue;
                }
                WeaponModSlotGroup group = WeaponModSlots.groupOfOrdinal(i);
                if (group == null) {
                    continue;
                }
                int groupIndex = WeaponModSlots.indexInGroup(i);
                if (!modItem.supportsSlot(profile, group.id(), groupIndex)) {
                    continue;
                }
                if (stack.getItem() instanceof RivenItem riven && RivenItem.dataOf(stack) == null) {
                    continue;
                }
                if (!seenItems.add(stack.getItem())) {
                    continue;
                }
                CompoundTag entry = new CompoundTag();
                entry.putString(TAG_GROUP, group.id().toString());
                entry.putInt(TAG_INDEX, groupIndex);
                entry.put(TAG_STACK, stack.save(BuiltinProvider.INSTANCE));
                list.add(entry);
            }
        }
        // 无损保留旧 xlvlib_mods 中未被当前状态管理的条目（未知组/超出当前 count 的原始条目，含扩展字段）
        CompoundTag existingRoot = ItemNbtHelper.getTag(weapon);
        CompoundTag existingMods = existingRoot.contains(KEY, Tag.TAG_COMPOUND) ? existingRoot.getCompound(KEY) : null;
        final CompoundTag merged = mergeTag(existingMods, list);
        ItemNbtHelper.updateTag(weapon, root -> {
            if (merged == null) {
                root.remove(KEY);
            } else {
                root.put(KEY, merged);
            }
        });
            return true;
    }

    /** 兼容入口：忽略写入结果（需要判断是否真正落盘的调用方使用 {@link #writeChecked}）。 */
    public static void write(ItemStack weapon, ItemStack[] view) {
        writeChecked(weapon, view);
    }

    /**
     * 纯函数：某条 xlvlib_mods 记录是否由当前注册表管理（group 为已注册槽组且 index 在 {@code 0..count-1}）。
     * 未被管理的条目（未知/暂缺组、缩槽后超出 count 的旧下标、缺少 group/index 的原始垃圾）由写入原样保留。
     */
    public static boolean isManagedEntryTag(@Nullable CompoundTag entry) {
        if (entry == null || !entry.contains(TAG_GROUP, Tag.TAG_STRING) || !entry.contains(TAG_INDEX, Tag.TAG_INT)) {
            return false;
        }
        ResourceLocation groupId = ResourceLocation.tryParse(entry.getString(TAG_GROUP));
        WeaponModSlotGroup group = WeaponModSlots.get(groupId);
        if (group == null) {
            return false;
        }
        int index = entry.getInt(TAG_INDEX);
        return index >= 0 && index < group.count();
    }

    /**
     * 纯函数：把当前受管槽位生成的 {@code managedEntries} 与旧 {@code xlvlib_mods} 中所有未受管原始条目合并。
     * 旧条目（含未知组、超出当前 count 的溢出条目、未知扩展字段/未知顶层键）深拷贝保留；受管条目只来自新列表，
     * 因此同一原始条目不会同时以受管与保留两份出现（防重复）。返回 null 表示应移除 {@code xlvlib_mods} 键。
     */
    @Nullable
    public static CompoundTag mergeTag(@Nullable CompoundTag existingModsTag, @Nullable ListTag managedEntries) {
        CompoundTag out = existingModsTag == null ? new CompoundTag() : existingModsTag.copy();
        out.putInt(TAG_VERSION, VERSION);
        ListTag merged = new ListTag();
        if (managedEntries != null) {
            for (int i = 0; i < managedEntries.size(); i++) {
                merged.add(managedEntries.get(i).copy());
            }
        }
        if (existingModsTag != null && existingModsTag.get(TAG_MODS) instanceof ListTag oldList) {
            for (int i = 0; i < oldList.size(); i++) {
                Tag raw = oldList.get(i);
                if (raw instanceof CompoundTag oldEntry && !isManagedEntryTag(oldEntry)) {
                    merged.add(oldEntry.copy());
                }
            }
        }
        out.remove(TAG_MODS);
        if (!merged.isEmpty()) {
            out.put(TAG_MODS, merged);
        }
        boolean hasExtras = false;
        for (String key : out.getAllKeys()) {
            if (!TAG_VERSION.equals(key) && !TAG_MODS.equals(key)) {
                hasExtras = true;
            }
        }
        if (merged.isEmpty() && !hasExtras) {
            return null;
        }
        return out;
    }

    private static void warnOnce(String key, String message, Object... args) {
        if (WARNED.add(key)) {
            LOGGER.warn(message, args);
        }
    }

    private record Candidate(int ordinal, ItemStack stack) {
    }
}
