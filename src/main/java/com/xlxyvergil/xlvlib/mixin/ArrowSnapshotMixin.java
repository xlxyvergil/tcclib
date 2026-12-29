package com.xlxyvergil.xlvlib.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xlxyvergil.xlvlib.bow.BowImpact;
import com.xlxyvergil.xlvlib.bow.BowContracts;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.xlxyvergil.xlvlib.bow.BowSnapshotData;
import com.xlxyvergil.xlvlib.bow.BowSnapshotHolder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.projectile.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractArrow.class)
public abstract class ArrowSnapshotMixin implements BowSnapshotHolder {
    @Unique private BowContracts.Snapshot xlvlib$bowSnapshot;

    @Override public BowContracts.Snapshot xlvlib$getBowSnapshot() { return xlvlib$bowSnapshot; }
    @Override public void xlvlib$setBowSnapshot(BowContracts.Snapshot snapshot) {
        xlvlib$bowSnapshot = BowSnapshotData.sanitize(snapshot);
    }

    /** Vanilla's level-based ProjectileUtil discards the intersection and returns target.position(). */
    @Inject(method = "findHitEntity", at = @At("RETURN"), cancellable = true)
    private void xlvlib$preserveIntersection(Vec3 start, Vec3 end, CallbackInfoReturnable<EntityHitResult> cir) {
        EntityHitResult hit = cir.getReturnValue();
        if (hit == null) return;
        AABB box = hit.getEntity().getBoundingBox().inflate(0.3F);
        box.clip(start, end).ifPresent(point -> cir.setReturnValue(new EntityHitResult(hit.getEntity(), point)));
    }

    @WrapMethod(method = "onHitEntity")
    private void xlvlib$hitScope(EntityHitResult result, Operation<Void> original) {
        AbstractArrow self = (AbstractArrow) (Object) this;
        try (BowImpact.Context ignored = BowImpact.begin(self, result)) {
            original.call(result);
        }
    }

    @WrapOperation(method = "onHitEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean xlvlib$impactDamage(Entity target, DamageSource source, float amount, Operation<Boolean> original) {
        AbstractArrow self = (AbstractArrow) (Object) this;
        boolean result = original.call(target, source, BowImpact.damage(self, target, amount));
        BowImpact.afterHurt(self, target, result);
        return result;
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void xlvlib$saveBowSnapshot(CompoundTag tag, CallbackInfo ci) {
        if (xlvlib$bowSnapshot != null) tag.put("xlvlibBowSnapshot", BowSnapshotData.write(xlvlib$bowSnapshot));
        else tag.remove("xlvlibBowSnapshot");
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void xlvlib$loadBowSnapshot(CompoundTag tag, CallbackInfo ci) {
        xlvlib$bowSnapshot = tag.contains("xlvlibBowSnapshot", Tag.TAG_COMPOUND)
                ? BowSnapshotData.read(tag.getCompound("xlvlibBowSnapshot")) : null;
    }
}
