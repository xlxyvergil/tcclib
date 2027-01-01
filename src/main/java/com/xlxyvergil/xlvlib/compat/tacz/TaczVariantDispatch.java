package com.xlxyvergil.xlvlib.compat.tacz;

import com.xlxyvergil.xlvlib.effect.TriggeredEffects;
import com.xlxyvergil.xlvlib.weapon.StackEffectHandler;
import com.xlxyvergil.xlvlib.weapon.api.*;
import net.minecraft.server.level.ServerPlayer;

/** Only loaded by the optional TaCZ event handler. */
public final class TaczVariantDispatch {
    private TaczVariantDispatch() { }

    private static TaczVariantBehavior behavior(WeaponModContext ctx) {
        var definition = WeaponModItem.definitionOf(ctx.modStack());
        var behavior = definition == null ? null : VariantBehaviors.get(definition.id());
        return behavior instanceof TaczVariantBehavior tacz ? tacz : null;
    }

    public static void fire(WeaponModItem item, GunFireContext ctx) {
        TaczVariantBehavior behavior = behavior(ctx);
        WeaponModEffectTypes.apply(ctx);
        if (behavior != null) behavior.onGunFire(ctx);
    }

    public static void headshot(WeaponModItem item, GunHeadshotContext ctx) {
        TaczVariantBehavior behavior = behavior(ctx);
        WeaponModEffectTypes.apply(ctx);
        TriggeredEffects.apply(ctx.attacker(), ctx.modStack(), TriggeredEffects.ON_HEADSHOT);
        if (ctx.attacker() instanceof ServerPlayer player)
            StackEffectHandler.applyCard(player, ctx.modStack(), TriggeredEffects.ON_HEADSHOT);
        if (behavior != null) behavior.onGunHeadshot(ctx);
    }

    public static void kill(WeaponModItem item, GunKillContext ctx) {
        TaczVariantBehavior behavior = behavior(ctx);
        WeaponModEffectTypes.apply(ctx);
        TriggeredEffects.apply(ctx.attacker(), ctx.modStack(), TriggeredEffects.ON_GUN_KILL);
        if (ctx.attacker() instanceof ServerPlayer player)
            StackEffectHandler.applyCard(player, ctx.modStack(), TriggeredEffects.ON_GUN_KILL);
        if (ctx.headshot()) {
            TriggeredEffects.apply(ctx.attacker(), ctx.modStack(), TriggeredEffects.ON_HEADSHOT_KILL);
            if (ctx.attacker() instanceof ServerPlayer player)
                StackEffectHandler.applyCard(player, ctx.modStack(), TriggeredEffects.ON_HEADSHOT_KILL);
        }
        if (behavior != null) behavior.onGunKill(ctx);
    }

    public static void hurtPre(WeaponModItem item, GunHurtContext ctx) {
        TaczVariantBehavior behavior = behavior(ctx);
        WeaponModEffectTypes.apply(ctx);
        if (behavior != null) behavior.onGunHurtPre(ctx);
    }
}
