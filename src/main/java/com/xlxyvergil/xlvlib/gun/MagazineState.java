package com.xlxyvergil.xlvlib.gun;

import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.resource.pojo.data.gun.FeedType;
import com.xlxyvergil.xlvlib.compat.taa.TaaAmmoCapacity;
import com.xlxyvergil.xlvlib.compat.taa.TaaCapacitySupport;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * 弹药状态快照：一次读齐「有没有枪 / 供弹方式 / 弹匣内弹药 / 弹匣容量是否可用及其值」，只暴露谓词。
 * <p>
 * <b>刻意没有膛内（chamber / hasBulletInBarrel）维度。</b>旧实现把「膛内是否已上膛」当成回补前置条件，
 * 导致同一把枪在不同调用点行为不同（有的先补膛内、有的不补）。膛内是 TACZ 换弹流程的中间态，
 * 不属于「弹药够不够」这件事，因此本记录不再表示它，回补逻辑也就不再碰它。
 * </p>
 * <p>
 * {@link FeedType#INVENTORY}（背包直读，没有弹匣概念）一律视为不可回补、也不存在「弹匣已满」。
 * </p>
 * <p>
 * <b>TAA 可选容量适配：</b>有效容量只来自 TAA {@code AmmoCapacityHelper.getEffectiveCapacity}
 * （经独立适配类 {@link TaaAmmoCapacity}）。只有 TAA 实际加载、版本不低于 1.4.10 且容量 API 存在时才调用
 * （闸门 {@link TaaCapacitySupport#isAvailable()}）；否则或调用发生链接/运行时异常时，本类返回
 * {@code capacityAvailable=false, magCapacity=0} 的禁用态：{@link #isMagazineFull()} 与 {@link #canRegen()}
 * 一律为 false，{@link #of} 仍然正常识别 TaCZ 枪械/供弹方式/弹匣内弹药。绝不会在缺失或不兼容时猜测或手算容量。
 * 依赖 TAA 的内容模组 TOML 硬性要求 TAA {@code [1.4.10,)}，正常安装时走同一条 TAA 权威口径，行为与原先一致。
 * </p>
 *
 * @param hasGun             手持物是否为 TACZ 枪械
 * @param feedType           供弹方式；{@code hasGun} 为 false 或枪械数据缺失时为 {@code null}
 * @param magInside          当前弹匣内弹药数
 * @param magCapacity        经 TAA 读取的有效容量；{@code capacityAvailable=false} 时恒为 0（不可用哨兵）
 * @param capacityAvailable  TAA 容量能力本次是否成功取得权威容量值
 */
public record MagazineState(boolean hasGun, @Nullable FeedType feedType, int magInside, int magCapacity,
                            boolean capacityAvailable) {

    /** 手上没有枪时的哨兵值：所有谓词一律为 false。 */
    private static final MagazineState NOT_A_GUN = new MagazineState(false, null, 0, 0, false);

    public MagazineState {
        if (!capacityAvailable) {
            magCapacity = 0;
        }
    }

    /** 已知是 TaCZ 枪械、但 TAA 容量能力被禁用（缺失/版本不满足/不兼容）时的状态。 */
    public static MagazineState capacityDisabled(FeedType feedType, int magInside) {
        return new MagazineState(true, feedType, magInside, 0, false);
    }

    /**
     * 读取持有者手持物的弹药状态。
     * <p>容量口径与 TACZ 的 Z 面板 / HUD 一致：只有 {@link TaaCapacitySupport#isAvailable()} 为真时才经独立适配类
     * {@link TaaAmmoCapacity} 调用 TAA {@code getEffectiveCapacity}（含扩容弹匣、玩家枪械属性与 TAA 的外部修正）；
     * 缺失/不兼容时返回 {@link #capacityDisabled} 禁用态，不手算原生容量、不二次套用属性。</p>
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
                int inside = gun.getCurrentAmmoCount(held);
                if (!TaaCapacitySupport.isAvailable()) {
                    // 仅装 TaCZ、未装 TAA / TAA 版本过低或 API 不匹配：优雅禁用容量能力
                    return capacityDisabled(feedType, inside);
                }
                try {
                    int capacity = TaaAmmoCapacity.effectiveCapacity(held, gunData, holder);
                    return new MagazineState(true, feedType, inside, capacity, true);
                } catch (LinkageError | RuntimeException failure) {
                    TaaCapacitySupport.markUnavailable("taa capacity call failed: " + failure.getClass().getSimpleName());
                    return capacityDisabled(feedType, inside);
                }
            })
            .orElse(NOT_A_GUN);
    }

    /**
     * 弹匣是否已满：有枪、TAA 容量能力可用、不是背包直读、容量有效、且弹匣内弹药达到容量。
     * <p>容量能力禁用或容量为 0（枪械数据缺失）或弹药为负一律判 false —— 避免「0 >= 0」被误判成满弹匣。</p>
     */
    public boolean isMagazineFull() {
        return hasGun
            && capacityAvailable
            && feedType != null
            && feedType != FeedType.INVENTORY
            && magCapacity > 0
            && magInside >= 0
            && magInside >= magCapacity;
    }

    /**
     * 是否可以回补弹药：与 {@link #isMagazineFull()} 互斥。
     * 背包直读（{@link FeedType#INVENTORY}）不参与回补——它每次射击直接从背包取弹药，
     * 往「弹匣」里塞不会体现在射击上。容量能力禁用时恒为 false。
     */
    public boolean canRegen() {
        return hasGun
            && capacityAvailable
            && feedType != null
            && feedType != FeedType.INVENTORY
            && magCapacity > 0
            && magInside < magCapacity;
    }
}
