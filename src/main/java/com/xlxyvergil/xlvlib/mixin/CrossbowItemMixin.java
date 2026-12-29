package com.xlxyvergil.xlvlib.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xlxyvergil.xlvlib.bow.BowEngine;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CrossbowItem.class)
public abstract class CrossbowItemMixin {
    @WrapMethod(method = "performShooting")
    private void xlvlib$shotScope(Level level, LivingEntity shooter, InteractionHand hand, ItemStack weapon,
                                  float velocity, float inaccuracy, LivingEntity target, Operation<Void> original) {
        if (level.isClientSide) { original.call(level, shooter, hand, weapon, velocity, inaccuracy, target); return; }
        try (BowEngine.ShotScope ignored = BowEngine.beginShot(weapon, shooter)) {
            original.call(level, shooter, hand, weapon, velocity, inaccuracy, target);
        }
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "getChargeDuration", at = @At("RETURN"), cancellable = true)
    private static void xlvlib$chargeDuration(ItemStack weapon, LivingEntity shooter,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(com.xlxyvergil.xlvlib.bow.BowMath.chargeTicks(cir.getReturnValue(), BowEngine.drawSpeed(weapon, shooter)));
    }
}
