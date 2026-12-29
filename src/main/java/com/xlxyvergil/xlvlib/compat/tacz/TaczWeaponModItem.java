package com.xlxyvergil.xlvlib.compat.tacz;

import com.xlxyvergil.xlvlib.weapon.api.GunFireContext;
import com.xlxyvergil.xlvlib.weapon.api.GunHeadshotContext;
import com.xlxyvergil.xlvlib.weapon.api.GunHurtContext;
import com.xlxyvergil.xlvlib.weapon.api.GunKillContext;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import com.xlxyvergil.xlvlib.weapon.StackEffectHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;

/**
 * 可选 TaCZ 接入的卡牌基类：在通用 {@link WeaponModItem} 之上提供枪械事件钩子
 * （onGunFire / onGunHeadshot / onGunKill / onGunHurtPre 及其 *For 桥）。
 * 只有需要响应 TaCZ 枪械事件的卡牌才继承本类；通用 {@link WeaponModItem} 不引用任何 TaCZ 类型，
 * 未安装 TaCZ 时仍可加载与使用。持有者通用钩子 onHurt / onLivingDeath 仍在 {@link WeaponModItem}。
 */
public class TaczWeaponModItem extends WeaponModItem {

    public TaczWeaponModItem(Item.Properties properties, String... allowedVariantIds) {
        super(properties, allowedVariantIds);
    }


    /** 开火（服务端、扣弹前）；触发武器为开火枪。 */
    protected void onGunFire(GunFireContext ctx) {
    }

    /** 枪械爆头（非致死与致死共用一个钩子，用 {@link GunHeadshotContext#lethal()} 区分）。 */
    protected void onGunHeadshot(GunHeadshotContext ctx) {
    }

    /** 枪械击杀（含爆头击杀）。 */
    protected void onGunKill(GunKillContext ctx) {
    }

    /** 枪械命中结算 Pre（服务端），由开火快照分派到开火枪的安装项。 */
    protected void onGunHurtPre(GunHurtContext ctx) {
    }

    /** 开火桥：校验 ctx 非空、安装项物品为 this 且画像非空。 */
    public final void onGunFireFor(GunFireContext ctx) {
        if (ctx == null || ctx.profile() == null || ctx.installed() == null
                || ctx.installed().stack().getItem() != this) {
            return;
        }
        this.onGunFire(ctx);
    }

    /** 爆头桥。 */
    public final void onGunHeadshotFor(GunHeadshotContext ctx) {
        if (ctx == null || ctx.profile() == null || ctx.installed() == null
                || ctx.installed().stack().getItem() != this) {
            return;
        }
        com.xlxyvergil.xlvlib.effect.TriggeredEffects.apply(ctx.attacker(), ctx.modStack(),
                com.xlxyvergil.xlvlib.effect.TriggeredEffects.ON_HEADSHOT);
        if (ctx.attacker() instanceof ServerPlayer player) {
            StackEffectHandler.applyCard(player, ctx.modStack(),
                    com.xlxyvergil.xlvlib.effect.TriggeredEffects.ON_HEADSHOT);
        }
        this.onGunHeadshot(ctx);
    }

    /** 击杀桥。 */
    public final void onGunKillFor(GunKillContext ctx) {
        if (ctx == null || ctx.profile() == null || ctx.installed() == null
                || ctx.installed().stack().getItem() != this) {
            return;
        }
        com.xlxyvergil.xlvlib.effect.TriggeredEffects.apply(ctx.attacker(), ctx.modStack(),
                com.xlxyvergil.xlvlib.effect.TriggeredEffects.ON_GUN_KILL);
        if (ctx.attacker() instanceof ServerPlayer player) {
            StackEffectHandler.applyCard(player, ctx.modStack(),
                    com.xlxyvergil.xlvlib.effect.TriggeredEffects.ON_GUN_KILL);
        }
        if (ctx.headshot()) {
            com.xlxyvergil.xlvlib.effect.TriggeredEffects.apply(ctx.attacker(), ctx.modStack(),
                    com.xlxyvergil.xlvlib.effect.TriggeredEffects.ON_HEADSHOT_KILL);
            if (ctx.attacker() instanceof ServerPlayer player) {
                StackEffectHandler.applyCard(player, ctx.modStack(),
                        com.xlxyvergil.xlvlib.effect.TriggeredEffects.ON_HEADSHOT_KILL);
            }
        }
        this.onGunKill(ctx);
    }

    /** 命中 Pre 桥。 */
    public final void onGunHurtPreFor(GunHurtContext ctx) {
        if (ctx == null || ctx.profile() == null || ctx.installed() == null
                || ctx.installed().stack().getItem() != this) {
            return;
        }
        this.onGunHurtPre(ctx);
    }
}
