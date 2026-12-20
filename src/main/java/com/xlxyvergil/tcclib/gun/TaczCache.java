package com.xlxyvergil.tcclib.gun;

import com.tacz.guns.api.item.IGun;
import com.tacz.guns.resource.modifier.AttachmentPropertyManager;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * TACZ 属性缓存的唯一重算出口。
 *
 * <p>TACZ 的枪械面板 / HUD / 实际伤害读 {@code AttachmentPropertyManager} 的缓存；
 * 主手武器的改装件属性/生效集合变化时必须通知它重算。固定三级兜底：主手是枪 → 副手是枪 → 空栈。
 * 不区分客户端/服务端，面板与 HUD 两侧都依赖这条重算。</p>
 */
public final class TaczCache {

    private TaczCache() {
    }

    /** 通知 TACZ 重算当前实体的枪械属性缓存。 */
    public static void refreshHands(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        ItemStack mainHand = entity.getMainHandItem();
        if (isGun(mainHand)) {
            AttachmentPropertyManager.postChangeEvent(entity, mainHand);
            return;
        }
        ItemStack offHand = entity.getOffhandItem();
        if (isGun(offHand)) {
            AttachmentPropertyManager.postChangeEvent(entity, offHand);
            return;
        }
        AttachmentPropertyManager.postChangeEvent(entity, ItemStack.EMPTY);
    }

    private static boolean isGun(ItemStack stack) {
        return stack != null && !stack.isEmpty() && IGun.getIGunOrNull(stack) != null;
    }
}
