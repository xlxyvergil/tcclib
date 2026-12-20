package com.xlxyvergil.tcclib.weapon.api;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Objects;

/**
 * 属性收集上下文：同一把武器上已安装的全部有效改装件（按槽位升序，不可变）。
 * 供套装类宿主用 {@link #has(Item)} / {@link #has(Item, String)} 做「同一把武器」判定。
 */
public final class ModifierContext {

    private final List<InstalledWeaponMod> installedOnSameWeapon;

    public ModifierContext(List<InstalledWeaponMod> installedOnSameWeapon) {
        Objects.requireNonNull(installedOnSameWeapon, "installedOnSameWeapon");
        this.installedOnSameWeapon = List.copyOf(installedOnSameWeapon);
    }

    /** 同一把武器上的全部有效安装项（不可变、按槽位升序）。 */
    public List<InstalledWeaponMod> installedOnSameWeapon() {
        return this.installedOnSameWeapon;
    }

    /** 同一把武器上是否安装了该物品（任意变体）。 */
    public boolean has(Item modItem) {
        if (modItem == null) {
            return false;
        }
        for (InstalledWeaponMod installed : this.installedOnSameWeapon) {
            ItemStack stack = installed.stack();
            if (!stack.isEmpty() && stack.getItem() == modItem) {
                return true;
            }
        }
        return false;
    }

    /** 同一把武器上是否安装了该物品的指定变体（物品相同且 {@code profileOf(stack).variantId()} 相等）。 */
    public boolean has(Item modItem, String variantId) {
        if (modItem == null || variantId == null) {
            return false;
        }
        for (InstalledWeaponMod installed : this.installedOnSameWeapon) {
            ItemStack stack = installed.stack();
            if (stack.isEmpty() || stack.getItem() != modItem) {
                continue;
            }
            if (modItem instanceof WeaponModItem weaponModItem) {
                WeaponModProfile profile = weaponModItem.profileOf(stack);
                if (profile != null && variantId.equals(profile.variantId())) {
                    return true;
                }
            }
        }
        return false;
    }
}
