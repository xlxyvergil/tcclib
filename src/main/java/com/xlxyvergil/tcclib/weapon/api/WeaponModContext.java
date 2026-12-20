package com.xlxyvergil.tcclib.weapon.api;

import com.xlxyvergil.tcclib.fusion.FusionData;
import net.minecraft.world.item.ItemStack;

/**
 * 改装件钩子的公共上下文：触发武器、当前安装项、画像与融合数据。
 */
public interface WeaponModContext {

    /** 触发武器（当前主手栈，或 Chamber 快照的开火枪栈拷贝）。 */
    ItemStack weapon();

    /** 当前安装项（槽位 0..7 + 改装件栈）。 */
    InstalledWeaponMod installed();

    /** 当前改装件栈（= {@code installed().stack()}）。 */
    default ItemStack modStack() {
        return this.installed().stack();
    }

    /** 当前变体画像（非空）。 */
    WeaponModProfile profile();

    /** 当前改装件的融合数据。 */
    default FusionData fusion() {
        return FusionData.from(this.modStack());
    }
}
