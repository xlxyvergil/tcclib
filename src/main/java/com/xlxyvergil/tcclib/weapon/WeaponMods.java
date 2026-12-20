package com.xlxyvergil.tcclib.weapon;

import com.mojang.logging.LogUtils;
import com.xlxyvergil.tcclib.riven.RivenItem;
import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.tcclib.weapon.api.InstalledWeaponMod;
import com.xlxyvergil.tcclib.weapon.api.WeaponModItem;
import com.xlxyvergil.tcclib.weapon.api.WeaponModProfile;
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
 * 武器 {@code tcclib_mods} NBT 的编解码与结构校验（0.3.0 起取代旧 {@code tcc_mods}，不迁移旧数据）。
 *
 * <pre>
 * tcclib_mods: {
 *   version: 1 (int),
 *   mods: [ { group: "tcclib:normal" (string), index: 0 (int), stack: &lt;ItemStack.save&gt; }, ... ]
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
    private static final HolderLookup.Provider BUILTIN_REGISTRIES =
            RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);

    public static final String KEY = "tcclib_mods";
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

        List<Candidate> candidates = new ArrayList<>();
        Set<Integer> usedOrdinals = new HashSet<>();
        ListTag list = modsTag.getList(TAG_MODS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            try {
                if (!entry.contains(TAG_GROUP, Tag.TAG_STRING) || !entry.contains(TAG_INDEX, Tag.TAG_INT)) {
                    continue;
                }
                ResourceLocation groupId = ResourceLocation.tryParse(entry.getString(TAG_GROUP));
                WeaponModSlotGroup group = WeaponModSlots.get(groupId);
                if (group == null) {
                    continue;
                }
                int index = entry.getInt(TAG_INDEX);
                if (index < 0 || index >= group.count()) {
                    continue;
                }
                int ordinal = WeaponModSlots.ordinalOf(groupId, index);
                if (ordinal < 0 || !usedOrdinals.add(ordinal)) {
                    continue;
                }
                if (!entry.contains(TAG_STACK, Tag.TAG_COMPOUND)) {
                    continue;
                }
                CompoundTag stackTag = entry.getCompound(TAG_STACK);
                if (stackTag.isEmpty()) {
                    continue;
                }
                ItemStack stack = ItemStack.parseOptional(BUILTIN_REGISTRIES, stackTag);
                if (stack.isEmpty() || stack.getCount() != 1) {
                    continue;
                }
                if (!(stack.getItem() instanceof WeaponModItem modItem)) {
                    continue;
                }
                WeaponModProfile profile = modItem.profileOf(stack);
                if (profile == null) {
                    continue;
                }
                if (!modItem.supportsSlot(profile, groupId, index)) {
                    continue;
                }
                if (stack.getItem() instanceof RivenItem riven && RivenItem.dataOf(stack) == null) {
                    continue;
                }
                candidates.add(new Candidate(ordinal, stack));
            } catch (RuntimeException exception) {
                warnOnce("read:" + exception.getClass().getName() + ":" + exception.getMessage(),
                        "tcclib: 读取武器 tcclib_mods 条目异常，已跳过该条：{}", exception.toString());
            }
        }

        candidates.sort(Comparator.comparingInt(Candidate::ordinal));
        ItemStack[] slots = new ItemStack[slotCount()];
        java.util.Arrays.fill(slots, ItemStack.EMPTY);
        Set<Item> seenItems = new HashSet<>();
        for (Candidate candidate : candidates) {
            Item item = candidate.stack().getItem();
            if (!seenItems.add(item)) {
                // 同本体互斥（按物品身份，不分变体；裂罅整张只留一张）：首次出现的保留
                continue;
            }
            slots[candidate.ordinal()] = candidate.stack();
        }
        return new ReadView(slots, true);
    }

    /** 已安装的有效改装件（按全局序号升序、不可变）；无 {@code tcclib_mods} 键时 O(1) 返回空表。 */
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

    /** 武器根 tag 是否有 {@code tcclib_mods} 键（O(1)）。 */
    public static boolean hasModsKey(@Nullable ItemStack weapon) {
        if (weapon == null || weapon.isEmpty()) {
            return false;
        }
        CompoundTag tag = ItemNbtHelper.getTag(weapon);
        return tag.contains(KEY);
    }

    /** 该武器的 {@code tcclib_mods} 是否可写（无键或 version==1 可写；未知/损坏版本不可写）。 */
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
        return modsTag.contains(TAG_VERSION, Tag.TAG_INT) && modsTag.getInt(TAG_VERSION) == VERSION;
    }

    /**
     * 唯一写入口：把全局槽位视图（长度 = {@link #slotCount()}）写回武器根 tag 的 {@code tcclib_mods}
     * （原地改 {@code weapon} 的 tag，不替换 weapon 对象、不触碰其它键）。全空时移除键；未知版本不覆盖。
     */
    public static void write(ItemStack weapon, ItemStack[] view) {
        if (weapon == null || weapon.isEmpty()) {
            return;
        }
        if (!isWritable(weapon)) {
            warnOnce("write-readonly", "tcclib: 武器 tcclib_mods 版本未知或损坏，拒绝写入（只读）");
            return;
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
                entry.put(TAG_STACK, stack.save(BUILTIN_REGISTRIES));
                list.add(entry);
            }
        }
        final ListTag toWrite = list;
        ItemNbtHelper.updateTag(weapon, root -> {
            if (toWrite.isEmpty()) {
                root.remove(KEY);
            } else {
                CompoundTag modsTag = new CompoundTag();
                modsTag.putInt(TAG_VERSION, VERSION);
                modsTag.put(TAG_MODS, toWrite);
                root.put(KEY, modsTag);
            }
        });
    }

    private static void warnOnce(String key, String message, Object... args) {
        if (WARNED.add(key)) {
            LOGGER.warn(message, args);
        }
    }

    private record Candidate(int ordinal, ItemStack stack) {
    }
}
