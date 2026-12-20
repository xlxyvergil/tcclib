package com.xlxyvergil.tcclib.util;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.tacz.guns.api.GunProperties;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.resource.index.CommonGunIndex;
import com.tacz.guns.resource.modifier.AttachmentCacheProperty;
import com.tacz.guns.resource.pojo.data.gun.ExtraDamage;
import com.xlxyvergil.taa.util.AmmoCapacityHelper;
import com.xlxyvergil.tcclib.gun.MagazineState;
import com.xlxyvergil.tcclib.weapon.WeaponModCompatibility;
import com.xlxyvergil.tcclib.weapon.api.WeaponKind;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import javax.annotation.Nullable;

/**
 * 枪械类型判定与伤害读取的公共入口。
 * <p>所有「饰品只在某种枪械下生效」的判定都走这里，保证主手/副手、别名归一（dmr → rifle）口径一致。</p>
 */
public class GunTypeChecker {
    // 定义支持的枪械类型集合
    public static final Set<String> DMG_BOOST_GUN_TYPES = Set.of("rifle", "sniper", "smg", "mg", "rpg");
    public static final Set<String> SHOTGUN_GUN_TYPES = Set.of("shotgun");
    public static final Set<String> PISTOL_GUN_TYPES = Set.of("pistol");
    public static final Set<String> SNIPER_GUN_TYPES = Set.of("sniper");
    public static final Set<String> RIFLE_GUN_TYPES = Set.of("rifle");
    public static final Set<String> HEAVY_WEAPON_TYPES = Set.of("rpg", "mg");
    public static final Set<String> ALL_GUN_TYPES = Set.of("pistol", "rifle", "shotgun", "sniper", "smg", "mg", "rpg");
    public static final List<String> ALL_GUN_TYPES_LIST = List.of("pistol", "rifle", "shotgun", "sniper", "smg", "mg", "rpg");

    /**
     * 枪械类型 → 语言键。
     * <p>键归本库所有（{@code gun_type.tcclib.*}）：枪型分类是库定义的枚举，翻译随枚举走，
     * 内容模组不再各自复制一份。此前沿用旧内容模组的 {@code gun_type.tcc.*}，在只有库 + 新内容模组
     * 的组合下会显示成原始键名（缺翻译），故收敛到本库。</p>
     */
    private static final Map<String, String> GUN_TYPE_LANG_KEYS = Map.of(
        "pistol", "gun_type.tcclib.pistol",
        "rifle", "gun_type.tcclib.rifle",
        "shotgun", "gun_type.tcclib.shotgun",
        "sniper", "gun_type.tcclib.sniper",
        "smg", "gun_type.tcclib.smg",
        "mg", "gun_type.tcclib.mg",
        "rpg", "gun_type.tcclib.rpg"
    );

    /**
     * TACZ 新版本新增的枪械类型别名：判定时 DMR 一律按 rifle 处理。
     * 新增类型只要在这里登记，所有基于类型的限制、成就条件、伤害读取都会自动跟随。
     */
    private static final Map<String, String> GUN_TYPE_ALIASES = Map.of(
        "dmr", "rifle"
    );

    /** 把 TACZ 的枪械类型归一到本模组使用的类型字符串（dmr → rifle）。 */
    public static String normalizeGunType(String type) {
        if (type == null) {
            return null;
        }
        return GUN_TYPE_ALIASES.getOrDefault(type, type);
    }

    public static boolean isHoldingRifle(LivingEntity livingEntity) {
        return isHoldingValidGunType(livingEntity, RIFLE_GUN_TYPES);
    }

    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    public static String formatGunTypes(List<? extends String> gunTypes) {
        return gunTypes.stream()
            .map(type -> {
                String langKey = GUN_TYPE_LANG_KEYS.get(type);
                if (langKey != null) {
                    return net.minecraft.client.resources.language.I18n.get(langKey);
                }
                return type;
            })
            .collect(java.util.stream.Collectors.joining(", "));
    }

    public static boolean isHoldingValidGunType(LivingEntity livingEntity, Set<String> validTypes) {
        return matchesHeldGunType(livingEntity.getMainHandItem(), validTypes);
    }

    /**
     * 单件手持物是否是指定类型的 TACZ 枪械。
     * 拆出来供"主手或副手"判定复用，避免两处逻辑漂移。
     */
    private static boolean matchesHeldGunType(ItemStack heldItem, Set<String> validTypes) {
        IGun iGun = IGun.getIGunOrNull(heldItem);

        if (iGun != null) {
            ResourceLocation gunId = iGun.getGunId(heldItem);
            return TimelessAPI.getCommonGunIndex(gunId)
                .map(CommonGunIndex::getType)
                .map(GunTypeChecker::normalizeGunType)
                .map(validTypes::contains)
                .orElse(false);
        }

        return false;
    }

    /** 主手或副手任一持有指定类型的 TACZ 枪械。 */
    public static boolean isHoldingValidGunTypeEitherHand(LivingEntity livingEntity, Set<String> validTypes) {
        ItemStack mainHand = livingEntity.getMainHandItem();
        ItemStack offHand = livingEntity.getOffhandItem();
        if (matchesHeldGunType(mainHand, validTypes)) {
            return true;
        }
        // 副手与主手是同一个栈时（理论上不会发生）不必重复判定
        return offHand != mainHand && matchesHeldGunType(offHand, validTypes);
    }

    public static boolean isHoldingDmgBoostGunType(LivingEntity livingEntity) {
        return isHoldingValidGunType(livingEntity, DMG_BOOST_GUN_TYPES);
    }

    public static boolean isHoldingShotgun(LivingEntity livingEntity) {
        return isHoldingValidGunType(livingEntity, SHOTGUN_GUN_TYPES);
    }

    public static boolean isHoldingPistol(LivingEntity livingEntity) {
        return isHoldingValidGunType(livingEntity, PISTOL_GUN_TYPES);
    }

    public static boolean isHoldingSniper(LivingEntity livingEntity) {
        return isHoldingValidGunType(livingEntity, SNIPER_GUN_TYPES);
    }

    public static boolean isHoldingHeavyWeapon(LivingEntity livingEntity) {
        return isHoldingValidGunType(livingEntity, HEAVY_WEAPON_TYPES);
    }

    public static boolean isHoldingAnyGun(LivingEntity livingEntity) {
        return isHoldingValidGunType(livingEntity, ALL_GUN_TYPES);
    }

    /** 单件物品是否为弓/弩：原版 BowItem、CrossbowItem 及其子类，或使用拉弓/上弩动作的自定义物品。 */
    public static boolean isBowOrCrossbow(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (stack.getItem() instanceof BowItem || stack.getItem() instanceof CrossbowItem) {
            return true;
        }
        UseAnim anim = stack.getUseAnimation();
        return anim == UseAnim.BOW || anim == UseAnim.CROSSBOW;
    }

    /** 主手是否持有弓/弩。 */
    public static boolean isHoldingBowOrCrossbow(LivingEntity livingEntity) {
        return livingEntity != null && isBowOrCrossbow(livingEntity.getMainHandItem());
    }

    /**
     * 读取持枪者主手 TACZ 枪械的子弹实际伤害（TAA 计算后伤害：配件伤害 × 玩家枪械伤害属性 × 弹丸数），不限制枪械类型。<br>
     * 用于动态 tooltip 显示与服务端伤害结算。若主手不是枪械或无法读取，返回 0。
     */
    public static double getMainHandGunDamage(LivingEntity livingEntity) {
        return getMainHandGunDamage(livingEntity, ALL_GUN_TYPES);
    }

    /**
     * 读取持枪者主手 TACZ 枪械的子弹实际伤害，并限定枪械类型。<br>
     * 直接读取 TAA 计算后的实时缓存（配件伤害 × 玩家枪械伤害属性 × 弹丸数），与枪械面板显示的伤害一致。<br>
     * 仅当主手枪械类型属于 gunTypes 时才返回伤害值，否则返回 0。
     */
    public static double getMainHandGunDamage(LivingEntity livingEntity, Set<String> gunTypes) {
        if (livingEntity == null || gunTypes == null || gunTypes.isEmpty()) {
            return 0;
        }
        ItemStack gunStack = livingEntity.getMainHandItem();
        IGun iGun = IGun.getIGunOrNull(gunStack);
        if (iGun == null) {
            return 0;
        }
        ResourceLocation gunId = iGun.getGunId(gunStack);
        boolean typeMatched = TimelessAPI.getCommonGunIndex(gunId)
                .filter(index -> gunTypes.contains(normalizeGunType(index.getType())))
                .isPresent();
        if (!typeMatched) {
            return 0;
        }
        // 读取 TAA 计算后的伤害缓存（与枪械面板读取的 DamageModifier.ID 同一键：GunProperties.DAMAGE）
        IGunOperator operator = IGunOperator.fromLivingEntity(livingEntity);
        if (operator == null) {
            return 0;
        }
        AttachmentCacheProperty cache = operator.getCacheProperty();
        if (cache == null) {
            return 0;
        }
        LinkedList<ExtraDamage.DistanceDamagePair> damagePairs = cache.getCache(GunProperties.DAMAGE);
        if (damagePairs == null || damagePairs.isEmpty()) {
            return 0;
        }
        return damagePairs.getFirst().getDamage();
    }

    /** 主手是否为近战武器：按 {@link WeaponModCompatibility#classify(ItemStack)} 的总口径，仅合格近战武器为 true。 */
    public static boolean isHoldingMeleeWeapon(LivingEntity livingEntity) {
        return isMeleeWeapon(livingEntity.getMainHandItem());
    }

    /** 主手或副手任一持有近战武器。 */
    public static boolean isHoldingMeleeWeaponEitherHand(LivingEntity livingEntity) {
        ItemStack mainHand = livingEntity.getMainHandItem();
        ItemStack offHand = livingEntity.getOffhandItem();
        return isMeleeWeapon(mainHand) || (offHand != mainHand && isMeleeWeapon(offHand));
    }

    /** 单件物品是否为近战：必须是分类为 MELEE 的合格近战武器；召唤道具、食物、盔甲等均不算。 */
    private static boolean isMeleeWeapon(ItemStack stack) {
        WeaponKind kind = WeaponModCompatibility.classify(stack);
        return kind != null && kind.isMelee();
    }

    /**
     * 主手是否为一「弹匣已满」的 TACZ 枪械。
     * <p>口径已单点化到 {@link MagazineState#isMagazineFull()}：背包直读恒为 false、
     * 容量为 0 或弹药为负恒为 false、且**不含膛内那一发**。本方法仅为兼容旧调用点保留。</p>
     */
    public static boolean isHoldingGunWithFullMagazine(LivingEntity livingEntity) {
        return MagazineState.of(livingEntity, livingEntity.getMainHandItem()).isMagazineFull();
    }

    public static boolean isHoldingConfiguredGunTypes(LivingEntity livingEntity, List<? extends String> gunTypes) {
        return isHoldingValidGunType(livingEntity, new HashSet<>(gunTypes));
    }

    /** 主手或副手任一持有列表内类型的 TACZ 枪械。 */
    public static boolean isHoldingConfiguredGunTypesEitherHand(LivingEntity livingEntity, List<? extends String> gunTypes) {
        return isHoldingValidGunTypeEitherHand(livingEntity, new HashSet<>(gunTypes));
    }

    public static boolean matchesGunTypes(ResourceLocation gunId, List<? extends String> gunTypes) {
        if (gunId == null) {
            return false;
        }
        if (gunTypes == null || gunTypes.isEmpty()) {
            return true;
        }
        Set<String> validTypes = new HashSet<>(gunTypes);
        return TimelessAPI.getCommonGunIndex(gunId)
            .map(CommonGunIndex::getType)
            .map(GunTypeChecker::normalizeGunType)
            .map(validTypes::contains)
            .orElse(false);
    }

    /**
     * 某类枪械对应的伤害属性列表。
     *
     * <p>1.21.1：属性一律以 {@code Holder<Attribute>} 传递（{@code AttributeInstance} / 事件都收 Holder），
     * 所以返回类型从 {@code List<Attribute>} 改为 {@code List<Holder<Attribute>>}。</p>
     */
    public static List<Holder<Attribute>> getDamageAttributesForGunTypes(List<? extends String> gunTypes) {
        List<Holder<Attribute>> attributes = new ArrayList<>();
        attributes.add(AttributeHelper.BULLET_GUNDAMAGE);
        for (String type : gunTypes) {
            switch (type) {
                case "pistol" -> attributes.add(AttributeHelper.BULLET_GUNDAMAGE_PISTOL);
                case "rifle", "dmr" -> attributes.add(AttributeHelper.BULLET_GUNDAMAGE_RIFLE);
                case "shotgun" -> attributes.add(AttributeHelper.BULLET_GUNDAMAGE_SHOTGUN);
                case "sniper" -> attributes.add(AttributeHelper.BULLET_GUNDAMAGE_SNIPER);
                case "smg" -> attributes.add(AttributeHelper.BULLET_GUNDAMAGE_SMG);
                case "mg" -> attributes.add(AttributeHelper.BULLET_GUNDAMAGE_LMG);
                case "rpg" -> attributes.add(AttributeHelper.BULLET_GUNDAMAGE_LAUNCHER);
            }
        }
        return attributes;
    }
}
