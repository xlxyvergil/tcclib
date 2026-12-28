package com.xlxyvergil.xlvlib.combat;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import javax.annotation.Nullable;

/** A registered rule; source is null for direct health writes. */
public interface CombatRule {
    default float amplify(LivingEntity target, @Nullable DamageSource source, float amount) { return amount; }
    default float mitigate(LivingEntity target, @Nullable DamageSource source, float amount) { return amount; }
    default int cooldownTicks(LivingEntity target) { return 0; }
    default void afterDamage(LivingEntity target, DamageSource source) { }
}
