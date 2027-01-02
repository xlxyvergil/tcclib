package com.xlxyvergil.xlvlib.weapon.api;

import com.xlxyvergil.xlvlib.weapon.WeaponMods;
import com.xlxyvergil.xlvlib.riven.RivenItem;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlotGroup;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlots;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * 公开只读查询：某把武器上已安装的有效改装件（结构校验后、按槽位升序、不可变）。
 * 只读结构合法性（物品/变体/裂罅数据/同本体互斥），不判断当前持枪的武器类型准入。
 */
public final class InstalledWeaponMods {

    private InstalledWeaponMods() {
    }

    /** 结构校验后的有效安装列表（按 slot 升序、不可变）；武器为空/无键/未知版本返回空表。 */
    public static List<InstalledWeaponMod> installedOn(@Nullable ItemStack weapon) {
        return WeaponMods.readInstalled(weapon);
    }

    /** Look up an ordinary card by its complete definition ID. */
    public static Optional<InstalledWeaponMod> findByDefinition(@Nullable ItemStack weapon,
                                                                 @Nullable ResourceLocation definitionId) {
        if (definitionId == null) return Optional.empty();
        return WeaponMods.readInstalled(weapon).stream()
                .filter(entry -> definitionId.equals(com.xlxyvergil.xlvlib.weapon.WeaponModNbt.readVariantId(entry.stack()))
                        && WeaponModHosts.matches(entry.stack(), WeaponModHosts.header(definitionId)))
                .findFirst();
    }

    /** Find an installed ordinary card by its complete authoritative group key. */
    public static Optional<InstalledWeaponMod> findByGroup(@Nullable ItemStack weapon,
                                                            @Nullable ResourceLocation groupKey) {
        if (groupKey == null) return Optional.empty();
        return WeaponMods.readInstalled(weapon).stream()
                .filter(entry -> groupKey.equals(WeaponModHosts.conflictKey(entry.stack())))
                .findFirst();
    }

    /**
     * 受控写回：仅修改已安装在指定槽位上的那一件改装件自身的 NBT/数据（例如击杀计数），
     * 使其随卸下/重装保留。只在服务端权威侧调用。
     *
     * <p>流程：读取并确认武器可写 → 取当前安装栈的副本交给 {@code editor} → 校验编辑结果仍是
     * 同一物品、同一变体、数量 1、堆叠上限 1、仍允许该槽组、裂罅数据仍合法 → 用
     * {@link WeaponMods#write} 原地写回武器。任何校验失败、editor 返回空/换物品/改变体/抛异常
     * 都返回 {@code false} 且不改动武器。不允许通过本方法替换成另一件改装件。</p>
     *
     * @param weapon 携带 {@code xlvlib_mods} 的武器；只在服务端调用
     * @param group  槽组 id（如 {@code xlvlib:special}）
     * @param index  组内下标（从 0 开始）
     * @param editor 接收当前安装栈的独立副本并返回编辑后的栈；必须非空
     * @return 成功写回返回 {@code true}
     */
    public static boolean update(ItemStack weapon, @Nullable ResourceLocation group, int index,
                                 @Nullable UnaryOperator<ItemStack> editor) {
        if (weapon == null || weapon.isEmpty() || group == null || editor == null) {
            return false;
        }
        try {
            WeaponMods.ReadView view = WeaponMods.read(weapon);
            if (!view.writable()) {
                return false;
            }
            WeaponModSlotGroup slotGroup = WeaponModSlots.get(group);
            if (slotGroup == null || index < 0 || index >= slotGroup.count()) {
                return false;
            }
            int ordinal = WeaponModSlots.ordinalOf(group, index);
            if (ordinal < 0) {
                return false;
            }
            ItemStack[] slots = view.slots();
            ItemStack current = slots[ordinal];
            if (current == null || current.isEmpty() || !(current.getItem() instanceof WeaponModItem item)) {
                return false;
            }
            WeaponModProfile before = item.profileOf(current);
            if (before == null) {
                return false;
            }
            ItemStack edited = editor.apply(current.copy());
            if (edited == null || edited.isEmpty() || edited.getCount() != 1 || edited.getMaxStackSize() != 1) {
                return false;
            }
            if (edited.getItem() != current.getItem() || !(edited.getItem() instanceof WeaponModItem editedItem)) {
                return false;
            }
            WeaponModProfile after = editedItem.profileOf(edited);
            if (after == null || !before.variantId().equals(after.variantId())
                    || !java.util.Objects.equals(com.xlxyvergil.xlvlib.weapon.WeaponModNbt.readVariantId(current),
                            com.xlxyvergil.xlvlib.weapon.WeaponModNbt.readVariantId(edited))) {
                return false;
            }
            if (!editedItem.supportsSlot(after, group, index)) {
                return false;
            }
            if (editedItem instanceof RivenItem && RivenItem.dataOf(edited) == null) {
                return false;
            }
            slots[ordinal] = edited;
            return WeaponMods.writeChecked(weapon, slots);
        } catch (RuntimeException exception) {
            return false;
        }
    }
}
