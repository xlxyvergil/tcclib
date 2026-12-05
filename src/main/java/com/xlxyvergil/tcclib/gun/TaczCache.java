package com.xlxyvergil.tcclib.gun;

import com.tacz.guns.api.item.IGun;
import com.tacz.guns.resource.modifier.AttachmentPropertyManager;
import com.xlxyvergil.tcclib.items.BaseCurioItem;
import com.xlxyvergil.tcclib.util.CurioSearchHelper;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * TACZ 属性缓存的唯一重算出口。
 * <p>
 * TACZ 的枪械面板 / HUD / 实际伤害都读 {@code AttachmentPropertyManager} 算出来的缓存，
 * 佩戴饰品的属性修饰符一变就必须通知它重算。旧工程有 5 份同构实现，行为互相漂移，
 * 其中一种是「只拿主手物品去通知」，于是主手拿近战、副手拿枪时缓存永远不刷新。
 * 本类固定三级兜底：主手是枪 → 副手是枪 → 空栈。
 * </p>
 * <p>
 * <b>全库唯一允许调用 {@link AttachmentPropertyManager#postChangeEvent} 的地方就是这里。</b>
 * 其它类（BaseCurioItem、CurioEffectRefresher、各内容模组）一律经由本类。
 * </p>
 */
public final class TaczCache {

    private TaczCache() {
    }

    /** 完整刷新：先重建全部佩戴饰品的属性修饰符，再按三级兜底通知 TACZ 重算。 */
    public static void refresh(Player player) {
        refresh((LivingEntity) player);
    }

    /** 只通知 TACZ 重算手持枪械缓存，不动饰品属性修饰符。 */
    public static void refreshHands(Player player) {
        refreshHands((LivingEntity) player);
    }

    /** 只重建全部佩戴饰品的属性修饰符，不触发 TACZ 重算。 */
    public static void rebuild(Player player) {
        rebuild((LivingEntity) player);
    }

    /**
     * 完整刷新（实体版）：重建修饰符 → 通知 TACZ。
     * 顺序不能反：修饰符是 TACZ 计算的输入，先通知再重建会算出一轮旧值。
     */
    public static void refresh(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        rebuild(entity);
        refreshHands(entity);
    }

    /**
     * 通知 TACZ 重算属性缓存：主手是枪就用主手，否则副手是枪就用副手，都不是枪就传空栈。
     * <p>不按客户端/服务端分支——旧实现两侧都调，面板与 HUD 都依赖这条重算。</p>
     */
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

    /** 重建全部佩戴饰品的属性修饰符（先移除再重新施加），不触发 TACZ 重算。 */
    public static void rebuild(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        CurioSearchHelper.forEachEquippedStack(entity, stack -> {
            if (stack.getItem() instanceof BaseCurioItem item) {
                item.rebuildEffects(entity, stack);
            }
        });
    }

    private static boolean isGun(ItemStack stack) {
        return stack != null && !stack.isEmpty() && IGun.getIGunOrNull(stack) != null;
    }
}
