package com.xlxyvergil.xlvlib.weapon;

import com.xlxyvergil.xlvlib.weapon.api.WeaponKind;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModProfile;
import com.xlxyvergil.xlvlib.riven.RivenData;
import com.xlxyvergil.xlvlib.riven.RivenItem;
import com.xlxyvergil.xlvlib.util.GunTypeChecker;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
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
        // 通用装备适配 SPI：扩展模组注册的适配器优先于内置分类（TaCZ / 弓弩 / 近战）
        WeaponKind adapted = EquipmentAdapters.classify(stack);
        if (adapted != null) {
            return adapted;
        }
        // 可选 TaCZ 接入：仅安装 tacz 时加载后端类
        if (net.neoforged.fml.ModList.get().isLoaded("tacz")) {
            WeaponKind gunKind = com.xlxyvergil.xlvlib.compat.tacz.TaczGunBackend.classifyGun(stack);
            if (gunKind != null) {
                return gunKind;
            }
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
     * <p>镐（{@link PickaxeItem}）、锹（{@link ShovelItem}）、锄（{@link HoeItem}）、重锤（{@link MaceItem}）算近战；
     * 其它可执行 {@code PICKAXE_DIG} / {@code SHOVEL_DIG} 的物品、占用盔甲槽或可执行 {@code SHIELD_BLOCK} 的不算近战；
     * 三叉戟（{@link TridentItem}）算近战；其余要求可执行 {@link ItemAbilities#SWORD_DIG}，或物品默认攻击属性组件满足
     * {@code modifiers.compute(1.0, MAINHAND) > 1.0}。直接复用 {@link ItemAttributeModifiers#compute(double, EquipmentSlot)}
     * 计算总攻击值，不是简单判断“有正攻击修饰符”。只读物品默认/组件属性，不读实体加成或已安装改装件写入的动态修饰符。</p>
     */
    private static boolean isMeleeWeapon(ItemStack stack) {
        if (stack.getItem() instanceof PickaxeItem || stack.getItem() instanceof ShovelItem
                || stack.getItem() instanceof HoeItem || stack.getItem() instanceof MaceItem) {
            return true;
        }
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
    public static boolean acceptsTypeOn(@Nullable ItemStack weapon, @Nullable ItemStack modStack) {
        if (weapon == null || weapon.isEmpty() || modStack == null || modStack.isEmpty()) {
            return false;
        }
        if (modStack.getCount() != 1) {
            return false;
        }
        if (!(modStack.getItem() instanceof WeaponModItem item)) {
            return false;
        }
        if (item instanceof RivenItem) {
            RivenData data = RivenData.from(modStack);
            if (data == null) return false;
            var spec = com.xlxyvergil.xlvlib.riven.RivenTypeManager.byId(data.type());
            WeaponKind kind = classify(weapon);
            if (!WeaponTypeRestriction.matchesWeapon(spec, weapon, kind)) return false;
            if (spec.fireModes().isEmpty()) return true;
            return kind.isGun() && net.neoforged.fml.ModList.get().isLoaded("tacz")
                    && WeaponTypeRestriction.acceptsModes(spec, true,
                        com.xlxyvergil.xlvlib.compat.tacz.TaczGunBackend.fireModes(weapon));
        }
        WeaponModProfile profile = item.profileOf(modStack);
        if (profile == null) {
            return false;
        }
        if (item instanceof RivenItem && RivenData.from(modStack) == null) {
            return false;
        }
        WeaponKind kind = classify(weapon);
        if (kind == null || !profile.restriction().accepts(kind)) return false;
        var spec = WeaponTypeRestriction.parse(WeaponModDefinitions.source().rawJson(WeaponModNbt.readVariantId(modStack)));
        if (!WeaponTypeRestriction.matchesWeapon(spec, weapon, kind)) return false;
        if (!spec.fireModes().isEmpty()) {
            if (!kind.isGun() || !net.neoforged.fml.ModList.get().isLoaded("tacz")) return false;
            if (!WeaponTypeRestriction.acceptsModes(spec, true,
                    com.xlxyvergil.xlvlib.compat.tacz.TaczGunBackend.fireModes(weapon))) return false;
        }
        return true;
    }

    public static boolean canInstallOn(@Nullable ItemStack weapon, @Nullable ItemStack modStack) {
        return acceptsTypeOn(weapon, modStack)
                && ((WeaponModItem) modStack.getItem()).canBeInstalledOn(modStack, weapon);
    }
}
