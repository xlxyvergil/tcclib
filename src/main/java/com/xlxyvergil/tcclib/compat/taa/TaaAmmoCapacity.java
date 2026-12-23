package com.xlxyvergil.tcclib.compat.taa;

import com.tacz.guns.resource.pojo.data.gun.GunData;
import com.xlxyvergil.taa.util.AmmoCapacityHelper;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * 独立的 TAA 弹药容量适配类：本类是整个 TCCLib 中唯一直接调用
 * {@link AmmoCapacityHelper#getEffectiveCapacity(ItemStack, GunData, LivingEntity)} 的类。
 *
 * <p><b>调用前提：</b>只能经 {@link TaaCapacitySupport#isAvailable()} 判定「TAA 实际已加载、版本不低于
 * {@value TaaCapacitySupport#MIN_VERSION}、且容量 API 方法存在」之后，由 {@code gun.MagazineState} 调用。
 * TAA 缺失或版本不满足时本类不得被触达（因此不会发生 {@code NoClassDefFoundError}/{@code NoSuchMethodError}），
 * 由 {@code MagazineState} 返回「容量能力不可用」的禁用态。若调用仍抛出链接错误/运行时异常，调用方捕获并
 * 永久禁用该能力，绝不改用猜测值或手算值替代 TAA 的权威容量。</p>
 */
public final class TaaAmmoCapacity {

    private TaaAmmoCapacity() {
    }

    /** 直接委托 TAA 的权威有效容量口径（含扩容弹匣、玩家枪械属性与 TAA 外部修正）。 */
    public static int effectiveCapacity(ItemStack held, GunData gunData, LivingEntity holder) {
        return AmmoCapacityHelper.getEffectiveCapacity(held, gunData, holder);
    }
}
