package com.xlxyvergil.tcclib.gun;

import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.resource.pojo.data.gun.FeedType;
import com.xlxyvergil.taa.util.AmmoCapacityHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * 弹药状态快照：一次读齐「有没有枪 / 供弹方式 / 弹匣内弹药 / 弹匣容量」，只暴露两个谓词。
 * <p>
 * <b>刻意没有膛内（chamber / hasBulletInBarrel）维度。</b>旧实现把「膛内是否已上膛」当成回补前置条件，
 * 导致同一把枪在不同调用点行为不同（有的先补膛内、有的不补）。膛内是 TACZ 换弹流程的中间态，
 * 不属于「弹药够不够」这件事，因此本记录不再表示它，回补逻辑也就不再碰它。
 * </p>
 * <p>
 * {@link FeedType#INVENTORY}（背包直读，没有弹匣概念）一律视为不可回补、也不存在「弹匣已满」。
 * </p>
 *
 * @param hasGun      手持物是否为 TACZ 枪械
 * @param feedType    供弹方式；{@code hasGun} 为 false 或枪械数据缺失时为 {@code null}
 * @param magInside   当前弹匣内弹药数
 * @param magCapacity 最终弹匣容量（经 TAA {@code getEffectiveCapacity} 读取的有效容量）
 */
public record MagazineState(boolean hasGun, @Nullable FeedType feedType, int magInside, int magCapacity) {

    /** 手上没有枪时的哨兵值：所有谓词一律为 false。 */
    private static final MagazineState NOT_A_GUN = new MagazineState(false, null, 0, 0);

    /**
     * 读取持有者手持物的弹药状态。
     * <p>容量口径与 TACZ 的 Z 面板 / HUD 一致：直接经
     * {@link AmmoCapacityHelper#getEffectiveCapacity(ItemStack, com.tacz.guns.resource.pojo.data.gun.GunData, LivingEntity)}
     * 取得有效容量（含扩容弹匣、玩家枪械属性与 TAA 的外部修正），本类不再手算原生容量或二次套用属性。</p>
     */
    public static MagazineState of(@Nullable LivingEntity holder, @Nullable ItemStack held) {
        if (holder == null || held == null || held.isEmpty()) {
            return NOT_A_GUN;
        }
        IGun gun = IGun.getIGunOrNull(held);
        if (gun == null) {
            return NOT_A_GUN;
        }
        ResourceLocation gunId = gun.getGunId(held);
        if (gunId == null) {
            return NOT_A_GUN;
        }
        return TimelessAPI.getCommonGunIndex(gunId)
            .map(index -> {
                var gunData = index.getGunData();
                FeedType feedType = gunData.getReloadData() == null
                    ? null
                    : gunData.getReloadData().getType();
                int capacity = AmmoCapacityHelper.getEffectiveCapacity(held, gunData, holder);
                return new MagazineState(true, feedType, gun.getCurrentAmmoCount(held), capacity);
            })
            .orElse(NOT_A_GUN);
    }

    /**
     * 弹匣是否已满：有枪、不是背包直读、容量有效、且弹匣内弹药达到容量。
     * <p>容量为 0（枪械数据缺失）或弹药为负一律判 false —— 这两道闸沿袭旧
     * {@code GunTypeChecker#isHoldingGunWithFullMagazine} 的防御，避免「0 >= 0」被误判成满弹匣。</p>
     */
    public boolean isMagazineFull() {
        return hasGun
            && feedType != null
            && feedType != FeedType.INVENTORY
            && magCapacity > 0
            && magInside >= 0
            && magInside >= magCapacity;
    }

    /**
     * 是否可以回补弹药：与 {@link #isMagazineFull()} 互斥。
     * 背包直读（{@link FeedType#INVENTORY}）不参与回补——它每次射击直接从背包取弹药，
     * 往「弹匣」里塞不会体现在射击上。
     */
    public boolean canRegen() {
        return hasGun
            && feedType != null
            && feedType != FeedType.INVENTORY
            && magCapacity > 0
            && magInside < magCapacity;
    }
}
