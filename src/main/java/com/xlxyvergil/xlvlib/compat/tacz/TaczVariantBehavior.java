package com.xlxyvergil.xlvlib.compat.tacz;

import com.xlxyvergil.xlvlib.weapon.api.GunFireContext;
import com.xlxyvergil.xlvlib.weapon.api.GunHeadshotContext;
import com.xlxyvergil.xlvlib.weapon.api.GunHurtContext;
import com.xlxyvergil.xlvlib.weapon.api.GunKillContext;
import com.xlxyvergil.xlvlib.weapon.api.VariantBehavior;

/** Optional TaCZ callbacks. Register through VariantBehaviors, without subclassing an item. */
public interface TaczVariantBehavior extends VariantBehavior {
    default void onGunFire(GunFireContext context) { }
    default void onGunHeadshot(GunHeadshotContext context) { }
    default void onGunKill(GunKillContext context) { }
    default void onGunHurtPre(GunHurtContext context) { }
}
