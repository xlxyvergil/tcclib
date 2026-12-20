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
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.neoforge.common.ItemAbilities;

import javax.annotation.Nullable;

/**
 * 武器/改装件兼容性判定：武器分类、是否可改装、能否把某改装件装到某武器上。
 */
public final class WeaponModCompatibility {

    private WeaponModCompatibility() {
    }

    /**
     * 武器分类总口径（优先级固定）：
     * <ol>
     *   <li>TACZ {@link IGun} → {@code GUN}（枪型规范化；取不到 type/gunId 为未知枪型仍归 GUN）</li>
     *   <li>弓/弩 → {@code BOW}（BowItem、CrossbowItem、UseAnim.BOW/CROSSBOW）</li>
     *   <li>符合近战武器口径 → {@code MELEE}（见 {@link #isMeleeWeapon(ItemStack)}）</li>
     * </ol>
     * 其余物品（召唤道具、食物、盔甲、材料等）不分类，返回 {@code null}，不能进入改装栏位。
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
        if (GunTypeChecker.isBowOrCrossbow(stack)) {
            return WeaponKind.bow();
        }
        if (isMeleeWeapon(stack)) {
            return WeaponKind.melee();
        }
        return null;
    }

    /**
     * 近战武器口径：按下列顺序判定——
     *
     * <p>镐/锹（可执行 {@code PICKAXE_DIG} / {@code SHOVEL_DIG}）、占用盔甲槽或可执行 {@code SHIELD_BLOCK} 的不算近战；
     * 三叉戟（{@link TridentItem}）算近战；其余要求可执行 {@link ItemAbilities#SWORD_DIG}，或物品默认攻击属性组件满足
     * {@code modifiers.compute(1.0, MAINHAND) > 1.0}。直接复用 {@link ItemAttributeModifiers#compute(double, EquipmentSlot)}
     * 计算总攻击值，不是简单判断“有正攻击修饰符”。只读物品默认/组件属性，不读实体加成或已安装改装件写入的动态修饰符。</p>
     */
    private static boolean isMeleeWeapon(ItemStack stack) {
        if (stack.canPerformAction(ItemAbilities.PICKAXE_DIG) || stack.canPerformAction(ItemAbilities.SHOVEL_DIG)) {
            return false;
        }
        if (isArmorSlot(stack) || stack.canPerformAction(ItemAbilities.SHIELD_BLOCK)) {
            return false;
        }
        if (stack.getItem() instanceof TridentItem) {
            return true;
        }
        ItemAttributeModifiers modifiers = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS,
                stack.getItem().getDefaultAttributeModifiers(stack));
        return stack.canPerformAction(ItemAbilities.SWORD_DIG) || modifiers.compute(1.0D, EquipmentSlot.MAINHAND) > 1.0D;
    }

    /** 按可装备槽排除盔甲：HEAD / CHEST / LEGS / FEET 不参与近战判定。 */
    private static boolean isArmorSlot(ItemStack stack) {
        EquipmentSlot slot = stack.getEquipmentSlot();
        if (slot == null) {
            Equipable equipable = Equipable.get(stack);
            if (equipable != null) {
                slot = equipable.getEquipmentSlot();
            }
        }
        return slot == EquipmentSlot.HEAD || slot == EquipmentSlot.CHEST
                || slot == EquipmentSlot.LEGS || slot == EquipmentSlot.FEET;
    }

    /** 是否是可改装的武器：非空、数量 1、最大堆叠 1、且分类为枪械/弓弩/合格近战之一。 */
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
        return kind != null && profile.restriction().accepts(kind) && item.canBeInstalledOn(modStack, weapon);
    }
}
