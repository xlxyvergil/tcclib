package com.xlxyvergil.tcclib.util;

import com.tacz.guns.api.item.IGun;
import com.xlxyvergil.tcclib.gun.MagazineState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * 统一弹药回补入口：按弹匣容量百分比回补弹药。
 * <p>
 * 是否该回补、回补到多少，全部由 {@link MagazineState#canRegen()} 判定一次；
 * 具备「有枪 / 有弹匣 / 非背包直读 / 未满」四个前置条件才动手。容量口径与 TACZ 的
 * Z 面板 / HUD 一致（TAA 的兼容链算出最终容量）。
 * </p>
 * <p>
 * <b>行为变更（相对旧签名，SPLIT-PLAN §7.8）：</b>
 * </p>
 * <ol>
 *     <li><b>闭膛枪每次回补少一发。</b>旧实现会顺手把「膛内是否已上膛」补成 true 并从本次回补量里减 1，
 *     相当于额外赠送一发膛内弹；新实现不再碰膛内，因此闭膛枪每次比旧版少 1 发。</li>
 *     <li><b>膛内空不再被回补填上。</b>旧实现会在膛内为空时先塞一发给膛内；新实现完全不读也不写膛内状态，
 *     膛内由 TACZ 的换弹流程自行管理。</li>
 * </ol>
 * <p>
 * 删除这两个分支的理由：膛内是 TACZ 换弹流程的中间态，不属于「弹药够不够」这件事；
 * 两处调用点对它的处理方式不一致，导致同一把枪在不同来源的回补量不同。
 * </p>
 */
public final class AmmoRegenHelper {

    private AmmoRegenHelper() {}

    /**
     * 按容量百分比回补手持枪械的弹匣内弹药。
     *
     * @param entity       持枪实体（同时用于计算玩家的枪械容量属性）
     * @param held         手持物；不是 TACZ 枪械时静默返回
     * @param regenPercent 回补比例（0~1），按最终容量取整，至少 1 发
     */
    public static void regenAmmo(LivingEntity entity, ItemStack held, double regenPercent) {
        if (entity == null || held == null || held.isEmpty()) {
            return;
        }
        IGun iGun = IGun.getIGunOrNull(held);
        if (iGun == null) {
            return;
        }

        MagazineState state = MagazineState.of(entity, held);
        if (!state.canRegen()) {
            return;
        }

        int regenAmmo = (int) Math.max(1, Math.round(state.magCapacity() * regenPercent));
        int newAmmo = Math.min(state.magInside() + regenAmmo, state.magCapacity());
        iGun.setCurrentAmmoCount(held, newAmmo);
    }
}
