package com.xlxyvergil.tcclib.gun;

import com.tacz.guns.api.item.IGun;
import com.tacz.guns.entity.EntityKineticBullet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * 枪械的只读投影视图：只回答「拿的是哪把枪」，不向上游泄露任何 TACZ 对象。
 * <p>
 * 内容模组过去会直接从 {@code IGun} / {@code CommonGunIndex} / {@code EntityKineticBullet} 上取枪 id，
 * 于是每处都要 import TACZ，TACZ 一改包名就全崩。本类把这几处用法收敛成三个静态查询，
 * 对外只交出原版 {@link ResourceLocation}。
 * </p>
 * <p>
 * 视图本身恒不返回 {@code null}，{@link #gunId()} 可能为 {@code null}（手上不是枪）。
 * </p>
 */
public final class GunRef {

    @Nullable
    private final ResourceLocation gunId;

    private GunRef(@Nullable ResourceLocation gunId) {
        this.gunId = gunId;
    }

    /**
     * 读取玩家当前持枪的枪 id：主手优先，主手不是枪时退到副手；都不是枪则 {@link #gunId()} 为 {@code null}。
     */
    public static GunRef of(@Nullable Player player) {
        if (player == null) {
            return new GunRef(null);
        }
        ResourceLocation mainHand = gunIdOf(player.getMainHandItem());
        if (mainHand != null) {
            return new GunRef(mainHand);
        }
        return new GunRef(gunIdOf(player.getOffhandItem()));
    }

    /** 视图指向的枪 id；没有枪时为 {@code null}。 */
    @Nullable
    public ResourceLocation gunId() {
        return gunId;
    }

    /** 视图是否指向一把枪。 */
    public boolean hasGun() {
        return gunId != null;
    }

    /**
     * 从伤害源反查开枪的枪 id：先看直接实体（子弹本体），再看归属实体。
     * <p>替代旧工程里散落的 {@code source.getDirectEntity() instanceof EntityKineticBullet}</p>
     */
    @Nullable
    public static ResourceLocation gunIdFrom(@Nullable DamageSource source) {
        if (source == null) {
            return null;
        }
        ResourceLocation direct = gunIdFromBullet(source.getDirectEntity());
        if (direct != null) {
            return direct;
        }
        return gunIdFromBullet(source.getEntity());
    }

    /** 实体是 TACZ 动能子弹时返回其枪 id，否则 {@code null}。 */
    @Nullable
    public static ResourceLocation gunIdFromBullet(@Nullable Entity entity) {
        if (entity instanceof EntityKineticBullet bullet) {
            return bullet.getGunId();
        }
        return null;
    }

    @Nullable
    private static ResourceLocation gunIdOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        IGun gun = IGun.getIGunOrNull(stack);
        return gun == null ? null : gun.getGunId(stack);
    }
}
