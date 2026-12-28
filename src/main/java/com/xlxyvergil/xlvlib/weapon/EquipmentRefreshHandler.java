package com.xlxyvergil.xlvlib.weapon;

import com.xlxyvergil.xlvlib.weapon.WeaponMods;
import com.xlxyvergil.xlvlib.gun.TaczCache;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.bus.api.SubscribeEvent;

/**
 * 主手装备变化时刷新 TACZ 缓存（旧版改装件基类 onEquip/onUnequip 里的
 * {@code TaczCache.refreshHands} 统一迁到这里）。
 *
 * <p>只要换入或换出的主手栈带 {@code xlcc_mods} 键（O(1) 检查）就刷新；不区分客户端/服务端。
 * 由 {@code XlccEvents.register} 显式注册到 game bus。</p>
 */
public final class EquipmentRefreshHandler {

    private EquipmentRefreshHandler() {
    }

    @SubscribeEvent
    public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        if (event.getSlot() != EquipmentSlot.MAINHAND) {
            return;
        }
        if (WeaponMods.hasModsKey(event.getFrom()) || WeaponMods.hasModsKey(event.getTo())) {
            TaczCache.refreshHands(event.getEntity());
        }
    }
}
