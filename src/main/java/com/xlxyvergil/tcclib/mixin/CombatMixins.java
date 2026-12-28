package com.xlxyvergil.tcclib.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import com.xlxyvergil.tcclib.combat.CombatRegistry;
import com.xlxyvergil.tcclib.combat.HealthWriteScope;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.syncher.SyncedDataHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

public final class CombatMixins {
    private CombatMixins() { }
    @Mixin(LivingEntity.class)
    public interface HealthId {
        @Accessor("dead") boolean tcclib$isDead();
        @Accessor("lastHurtByPlayerTime") void tcclib$setLastHurtByPlayerTime(int ticks);
        @Accessor("DATA_HEALTH_ID") static EntityDataAccessor<Float> tcclib$healthId() { throw new AssertionError(); }
    }
    @Mixin(LivingEntity.class)
    public abstract static class Living {
        @Unique private static final ThreadLocal<Boolean> tcclib$effectTick = new ThreadLocal<>();
        @WrapOperation(method = "tickEffects", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/effect/MobEffectInstance;tick(Lnet/minecraft/world/entity/LivingEntity;Ljava/lang/Runnable;)Z"))
        private boolean tcclib$tickEffect(MobEffectInstance effect, LivingEntity entity, Runnable update, Operation<Boolean> original) {
            if (!CombatRegistry.hasRules() || entity.level().isClientSide || tcclib$effectTick.get() != null) return original.call(effect, entity, update);
            tcclib$effectTick.set(true);
            try { return original.call(effect, entity, update); } finally { tcclib$effectTick.remove(); }
        }
        @Inject(method = "hurt", at = @At("HEAD"))
        private void tcclib$beforeHurt(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir, @Share("tcclib$before") LocalFloatRef before) {
            if (CombatRegistry.hasRules()) before.set(((LivingEntity) (Object) this).getHealth());
        }
        @Inject(method = "hurt", at = @At("RETURN"))
        private void tcclib$afterHurt(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir, @Share("tcclib$before") LocalFloatRef before) {
            LivingEntity target = (LivingEntity) (Object) this;
            if (CombatRegistry.hasRules() && !target.level().isClientSide && cir.getReturnValueZ() && !target.isDeadOrDying()
                    && target.getHealth() < before.get() && tcclib$effectTick.get() == null) CombatRegistry.afterDamage(target, source);
        }
        @WrapOperation(method = "actuallyHurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;setHealth(F)V"))
        private void tcclib$normalWrite(LivingEntity self, float value, Operation<Void> original) { HealthWriteScope.normalWrite(self, value, original); }
        @WrapOperation(method = "readAdditionalSaveData", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;setHealth(F)V"))
        private void tcclib$loadWrite(LivingEntity self, float value, Operation<Void> original) { HealthWriteScope.markedWrite(self, value, original); }
    }
    @Mixin(Player.class)
    public abstract static class PlayerDamage {
        @WrapOperation(method = "actuallyHurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;setHealth(F)V"))
        private void tcclib$normalWrite(Player self, float value, Operation<Void> original) { HealthWriteScope.normalWrite(self, value, original); }
    }
    @Mixin(SynchedEntityData.class)
    public abstract static class Data {
        @Shadow @Final private SyncedDataHolder entity;
        @ModifyVariable(method = "set(Lnet/minecraft/network/syncher/EntityDataAccessor;Ljava/lang/Object;Z)V", at = @At("HEAD"), argsOnly = true, index = 2)
        private Object tcclib$health(Object value, @Local(argsOnly = true) EntityDataAccessor<?> key) {
            if (!(entity instanceof LivingEntity living) || key != HealthId.tcclib$healthId() || !(value instanceof Float next)) return value;
            if (!CombatRegistry.hasRules() || HealthWriteScope.consume(living, next)) return value;
            if (!living.isAddedToLevel() || living.isRemoved() || living.isDeadOrDying() || living.level().isClientSide
                    || living.getServer() == null || !living.getServer().isSameThread()) return value;
            float current = living.getHealth(), max = living.getMaxHealth();
            if (!Float.isFinite(current) || !Float.isFinite(next) || !Float.isFinite(max) || current > max || next >= current) return value;
            return CombatRegistry.directHealth(living, current, next);
        }
    }
}
