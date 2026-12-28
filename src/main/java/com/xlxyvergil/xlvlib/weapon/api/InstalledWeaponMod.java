package com.xlxyvergil.xlvlib.weapon.api;

import com.xlxyvergil.xlvlib.weapon.WeaponModSlotGroup;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlots;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.Objects;

/**
 * 武器上已安装的一项改装件：所在槽组（命名空间 id）+ 组内下标 + 改装件栈。
 *
 * <p>{@link #stack()} 是引擎从武器 NBT 反序列化出的独立栈（每次读取都是新副本）；
 * 钩子不得依赖其对象身份，也不要修改它。</p>
 *
 * @param group 槽组 id（如 {@code xlvlib:normal} / 扩展注册的 {@code xlcc:special}）
 * @param index 组内下标（0 起）
 * @param stack 改装件栈（非 null）
 */
public record InstalledWeaponMod(ResourceLocation group, int index, ItemStack stack) {

    public InstalledWeaponMod {
        Objects.requireNonNull(group, "group");
        Objects.requireNonNull(stack, "stack");
        WeaponModSlotGroup g = WeaponModSlots.get(group);
        if (g != null) {
            Objects.checkIndex(index, g.count());
        } else if (index < 0) {
            throw new IndexOutOfBoundsException(index);
        }
    }

    /** {@link #stack()} 的别名访问器。 */
    public ItemStack modStack() {
        return this.stack;
    }

    /** 该安装项在全局槽位视图中的序号（菜单/容器下标用）；槽组未注册时返回 -1。 */
    public int ordinal() {
        return WeaponModSlots.ordinalOf(this.group, this.index);
    }
}
