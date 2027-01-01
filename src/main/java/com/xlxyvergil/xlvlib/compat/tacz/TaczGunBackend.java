package com.xlxyvergil.xlvlib.compat.tacz;

import com.tacz.guns.api.GunProperties;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.resource.index.CommonGunIndex;
import com.tacz.guns.resource.modifier.AttachmentCacheProperty;
import com.tacz.guns.resource.pojo.data.gun.ExtraDamage;
import com.xlxyvergil.xlvlib.gun.MagazineState;
import com.xlxyvergil.xlvlib.util.GunTypeChecker;
import com.xlxyvergil.xlvlib.weapon.api.WeaponKind;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;

/**
 * TaCZ 可选接入层的实际实现：只有本类直接 import {@code com.tacz.*}。
 * 调用方必须先检查 {@code ModList.isLoaded("tacz")}，未安装 TaCZ 时不得触达本类，
 * 这样 XLVLib 的通用判定/属性/卡槽代码在无 TaCZ 环境可以正常加载。
 */
public final class TaczGunBackend {

    private TaczGunBackend() {
    }

    /** 若物品是 TaCZ 枪械返回 {@code WeaponKind.gun(type)}（类型未知也可），否则 null。 */
    @Nullable
    public static WeaponKind classifyGun(ItemStack stack) {
        IGun gun = IGun.getIGunOrNull(stack);
        if (gun == null) {
            return null;
        }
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

    /** Returns no modes if the gun or any declared mode is unrecognised. */
    public static Set<String> fireModes(ItemStack stack) {
        IGun gun = IGun.getIGunOrNull(stack);
        if (gun == null || gun.getGunId(stack) == null) return Set.of();
        var modes = TimelessAPI.getCommonGunIndex(gun.getGunId(stack))
                .map(CommonGunIndex::getGunData)
                .map(com.tacz.guns.resource.pojo.data.gun.GunData::getFireModeSet).orElse(null);
        if (modes == null || modes.isEmpty()) return Set.of();
        Set<String> result = new HashSet<>();
        for (var mode : modes) {
            if (mode == null) return Set.of();
            String name = mode.name().toLowerCase(java.util.Locale.ROOT);
            if (!Set.of("auto", "semi", "burst").contains(name)) return Set.of();
            result.add(name);
        }
        return Set.copyOf(result);
    }

    public static boolean matchesHeldGunType(ItemStack heldItem, Set<String> validTypes) {
        IGun iGun = IGun.getIGunOrNull(heldItem);
        if (iGun == null) {
            return false;
        }
        ResourceLocation gunId = iGun.getGunId(heldItem);
        return TimelessAPI.getCommonGunIndex(gunId)
                .map(CommonGunIndex::getType)
                .map(GunTypeChecker::normalizeGunType)
                .map(validTypes::contains)
                .orElse(false);
    }

    public static double mainHandGunDamage(LivingEntity livingEntity, Set<String> gunTypes) {
        ItemStack gunStack = livingEntity.getMainHandItem();
        IGun iGun = IGun.getIGunOrNull(gunStack);
        if (iGun == null) {
            return 0;
        }
        ResourceLocation gunId = iGun.getGunId(gunStack);
        boolean typeMatched = TimelessAPI.getCommonGunIndex(gunId)
                .filter(index -> gunTypes.contains(GunTypeChecker.normalizeGunType(index.getType())))
                .isPresent();
        if (!typeMatched) {
            return 0;
        }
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

    public static boolean magazineFull(LivingEntity livingEntity) {
        return MagazineState.of(livingEntity, livingEntity.getMainHandItem()).isMagazineFull();
    }

    public static boolean matchesGunTypes(ResourceLocation gunId, List<? extends String> gunTypes) {
        Set<String> validTypes = new HashSet<>(gunTypes);
        return TimelessAPI.getCommonGunIndex(gunId)
                .map(CommonGunIndex::getType)
                .map(GunTypeChecker::normalizeGunType)
                .map(validTypes::contains)
                .orElse(false);
    }
}
