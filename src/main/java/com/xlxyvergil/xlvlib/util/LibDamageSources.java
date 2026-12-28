package com.xlxyvergil.xlvlib.util;

import com.xlxyvergil.xlvlib.Xlvlib;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;

/**
 * xlvlib 自己的伤害来源。
 *
 * <p>伤害类型走数据包注册（{@code data/xlvlib/damage_type/heaven_fire_bleeding.json}），
 * 与旧工程 {@code xlcc:imaginary_damage} 的写法一致：Java 侧只持有一个
 * {@link ResourceKey}，真正注册由服务端 datapack 载入完成。</p>
 *
 * <p>与旧实现的差别：不再是 {@code xlcc:imaginary_damage}，因此不会命中内容模组给
 * {@code xlcc:imaginary_damage} 打的「虚数伤害」tag（护甲穿透、抗性、吸血排除等规则）。
 * 天火流血本来就是要真实扣血，这里按独立伤害类型处理，下游若要特殊规则可自行给
 * {@code xlvlib:heaven_fire_bleeding} 打 tag。</p>
 */
public final class LibDamageSources {

    /** 天火流血伤害类型：{@code xlvlib:heaven_fire_bleeding} 数据包路径。 */
    public static final ResourceKey<DamageType> HEAVEN_FIRE_BLEEDING =
        ResourceKey.create(Registries.DAMAGE_TYPE, Xlvlib.id("heaven_fire_bleeding"));

    private LibDamageSources() {
    }

    /**
     * 天火流血伤害。
     *
     * @param level    受击实体所在维度
     * @param attacker 伤害归属者（用于击杀计分与死亡提示），可为 null
     * @return 归因给 attacker 的伤害来源
     */
    public static DamageSource heavenFireBleeding(Level level, @Nullable Entity attacker) {
        Holder<DamageType> holder = level.registryAccess()
            .registryOrThrow(Registries.DAMAGE_TYPE)
            .getHolderOrThrow(HEAVEN_FIRE_BLEEDING);
        return new DamageSource(holder, attacker, attacker);
    }
}
