package com.xlxyvergil.tcclib.weapon;

import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.resource.index.CommonGunIndex;
import com.xlxyvergil.tcclib.weapon.api.WeaponKind;
import com.xlxyvergil.tcclib.weapon.api.WeaponModItem;
import com.xlxyvergil.tcclib.weapon.api.WeaponModProfile;
import com.xlxyvergil.tcclib.riven.RivenData;
import com.xlxyvergil.tcclib.riven.RivenItem;
import com.xlxyvergil.tcclib.util.GunTypeChecker;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.ItemAbilities;

import javax.annotation.Nullable;

/**
 * 武器/改装件兼容性判定：武器分类、是否可改装、能否把某改装件装到某武器上。
 */
public final class WeaponModCompatibility {

    private WeaponModCompatibility() {
    }

    /**
     * 武器分类：TACZ 枪 → GUN（枪型规范化；取不到 type/gunId 为未知枪型仍归 GUN）；
     * 否则近战口径 → MELEE；否则 {@code null}。
     */
    @Nullable
    public static WeaponKind classify(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        IGun gun = IGun.getIGunOrNull(stack);
        if (gun != null) {
            ResourceLocation gunId = gun.getGunId(stack);
            String gunType = null;
            if (gunId != null) {
                gunType = TimelessAPI.getCommonGunIndex(gunId)
                        .map(CommonGunIndex::getType)
                        .map(GunTypeChecker::normalizeGunType)
                        .orElse(null);
            }
            return WeaponKind.gun(gunType);
        }
        if (isMeleeWeapon(stack)) {
            return WeaponKind.melee();
        }
        return null;
    }

    /** 近战口径（复刻 tcclib {@code GunTypeChecker} 私有判定，不改 tcclib）。 */
    private static boolean isMeleeWeapon(ItemStack stack) {
        if (stack.canPerformAction(ItemAbilities.SWORD_DIG)) {
            return true;
        }
        // 1.21.1：物品属性修饰符改为 DataComponents + EquipmentSlotGroup，经 ItemStack.forEachModifier 读取
        final boolean[] positiveAttackDamage = {false};
        stack.forEachModifier(EquipmentSlot.MAINHAND, (holder, modifier) -> {
            if (holder.value() == Attributes.ATTACK_DAMAGE && modifier.amount() > 0) {
                positiveAttackDamage[0] = true;
            }
        });
        return positiveAttackDamage[0];
    }

    /** 是否是可改装的武器：非空、数量 1、最大堆叠 1、分类非空。 */
    public static boolean isModifiable(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getCount() == 1
                && stack.getMaxStackSize() == 1 && classify(stack) != null;
    }

    /**
     * 能否把 {@code modStack} 装到 {@code weapon} 上（只在安装点击时调用）。
     * 不检查同本体互斥（由会话/视图负责）。
     */
    public static boolean canInstallOn(@Nullable ItemStack weapon, @Nullable ItemStack modStack) {
        if (weapon == null || weapon.isEmpty() || modStack == null || modStack.isEmpty()) {
            return false;
        }
        if (modStack.getCount() != 1) {
            return false;
        }
        if (!(modStack.getItem() instanceof WeaponModItem item)) {
            return false;
        }
        WeaponModProfile profile = item.profileOf(modStack);
        if (profile == null) {
            return false;
        }
        if (item instanceof RivenItem && RivenData.from(modStack) == null) {
            return false;
        }
        WeaponKind kind = classify(weapon);
        return kind != null && profile.restriction().accepts(kind);
    }
}
