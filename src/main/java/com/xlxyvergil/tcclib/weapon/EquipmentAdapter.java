package com.xlxyvergil.tcclib.weapon;

import com.xlxyvergil.tcclib.weapon.api.WeaponKind;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * 通用装备适配 SPI：任何模组都可以声明「哪类物品算可改装装备」，把卡牌/模块安装体系扩展到枪械、弓弩、
 * 近战之外的自定义主手武器/工具等，无需修改 TCCLib 源码或注册枪型。**改装效果、属性与事件分派只在主手生效**：本 SPI 不提供饰品、盔甲或其它装备槽穿戴后的自动生效，也不做非主手宿主枚举。
 *
 * <p>适配器在构造期经 {@link EquipmentAdapters#register(EquipmentAdapter)} 注册；{@link #supports(ItemStack)}
 * 为真即表示该装备作为**主手**对象时可进入改装槽（{@code WeaponModCompatibility.isModifiable}）；不改变主手限定语义。返回的分类决定哪些
 * {@code WeaponRestriction} 接受它：默认分类为 {@code WeaponKind.equipment(id)}，可被
 * {@code WeaponRestriction.any()} 或 {@code WeaponRestriction.equipmentOnly()} 接受；需要按具体武器限定时，
 * 覆写 {@link #classify(ItemStack)}（例如返回 {@code WeaponKind.melee()} / {@code bow()} / {@code gun(type)}）。</p>
 */
public interface EquipmentAdapter {

    /** 稳定唯一 id（建议 {@code <namespace>:<path>}）。 */
    ResourceLocation id();

    /** 排序优先级：数值大者先评估；同优先级按 id 字符串字典序。 */
    default int priority() {
        return 0;
    }

    /** 该物品是否由此适配器接管为可改装装备（必须是无副作用、只读、线程安全的快速判定）。 */
    boolean supports(ItemStack stack);

    /** 该装备的分类；默认是 {@code WeaponKind.equipment(id().toString())}。 */
    @Nullable
    default WeaponKind classify(ItemStack stack) {
        return WeaponKind.equipment(id().toString());
    }
}
