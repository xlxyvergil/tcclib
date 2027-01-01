package com.xlxyvergil.xlvlib.combat;

import com.xlxyvergil.xlvlib.mixin.CombatMixins;
import com.xlxyvergil.xlvlib.shield.ShieldEngine;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Server-thread direct damage. Target exclusions belong to the caller. */
public final class DirectHealthDamage {
    private DirectHealthDamage() { }
    public static void strike(LivingEntity owner, LivingEntity target, float amount) {
        if (owner == null || target == null || owner == target || owner.level() != target.level()
                || target.level().isClientSide || owner.getServer() == null || !owner.getServer().isSameThread()
                || !owner.isAlive() || owner.isRemoved() || !target.isAlive() || target.isRemoved()
                || !Float.isFinite(amount) || amount <= 0.0F) return;
        var data = target.getEntityData();
        var healthId = CombatMixins.HealthId.xlvlib$healthId();
        float current = target.getHealth();
        boolean mirrored = current != data.get(healthId);
        if (!Float.isFinite(current) || current <= 0.0F) return;
        if (ShieldEngine.INSTANCE.blocksHealthDamage(target)) return;
        float reduced = CombatRegistry.cooldown(target, CombatRegistry.mitigate(target, null, amount));
        if (!Float.isFinite(reduced) || reduced <= 0.0F) return;
        float next = Math.max(0.0F, current - reduced);
        if (!(next < current)) return;
        HealthWriteScope.run(target, next, () -> {
            if (mirrored) target.setHealth(next); else data.set(healthId, next);
        });
        float actual = target.getHealth();
        if (!Float.isFinite(actual) || actual >= current) return;
        CombatRegistry.startCooldown(target);
        DamageSource source = owner instanceof Player player ? target.damageSources().playerAttack(player) : target.damageSources().mobAttack(owner);
        target.setLastHurtByMob(owner);
        if (owner instanceof Player player) {
            target.setLastHurtByPlayer(player);
            ((CombatMixins.HealthId) target).xlvlib$setLastHurtByPlayerTime(100);
        }
        target.getCombatTracker().recordDamage(source, current - actual);
        if (actual <= 0.0F && !target.isRemoved() && !((CombatMixins.HealthId) target).xlvlib$isDead()) target.die(source);
    }
    public static float snapshot(double value) {
        return !Double.isFinite(value) || value <= 0.0 ? 0.0F : (float) Math.min(value, Float.MAX_VALUE);
    }
}
