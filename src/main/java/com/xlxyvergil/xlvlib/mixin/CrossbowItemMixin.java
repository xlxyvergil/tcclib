package com.xlxyvergil.xlvlib.mixin;

import com.xlxyvergil.xlvlib.bow.BowEngine;
import com.xlxyvergil.xlvlib.bow.BowMath;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CrossbowItem.class)
public abstract class CrossbowItemMixin {
    @Inject(method = "getChargeDuration", at = @At("RETURN"), cancellable = true)
    private static void xlvlib$chargeDuration(ItemStack weapon, LivingEntity shooter, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(BowMath.chargeTicks(cir.getReturnValue(), BowEngine.drawSpeed(weapon, shooter)));
    }
}
