package com.xlxyvergil.xlvlib.mixin;

import com.tacz.guns.entity.EntityKineticBullet;
import com.tacz.guns.util.EntityUtil;
import com.xlxyvergil.xlvlib.bow.HeadshotRules;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Optional TaCZ compatibility (only applied when {@link XlvlibTaczMixinPlugin} reports TaCZ as
 * loaded): every TaCZ bullet hit classified by {@code EntityUtil.getHitResult} is re-evaluated
 * on the server with XLVLib's {@link HeadshotRules}, so TaCZ gun bullets share the same
 * multipart heuristic / datapack part selectors / {@code head_ranges} / upper-third rules as
 * XLVLib bows. Client-side results are left untouched.
 */
@Mixin(value = EntityUtil.class, remap = false)
public abstract class TaczEntityUtilMixin {
    @Inject(method = "getHitResult", at = @At("RETURN"), cancellable = true, remap = false)
    private static void xlvlib$taczHeadshotRules(Projectile bulletEntity, Entity entity, Vec3 startVec, Vec3 endVec,
            CallbackInfoReturnable<EntityKineticBullet.EntityResult> cir) {
        EntityKineticBullet.EntityResult result = cir.getReturnValue();
        if (result == null || result.getHitPos() == null || result.getEntity() == null) return;
        if (result.getEntity().level().isClientSide) return; // 仅服务端权威判定；客户端保持 TACZ 原行为
        boolean headshot = HeadshotRules.isHeadshot(result.getEntity(), result.getHitPos());
        if (headshot != result.isHeadshot()) {
            cir.setReturnValue(new EntityKineticBullet.EntityResult(result.getEntity(), result.getHitPos(), headshot));
        }
    }
}
