package com.xlxyvergil.xlvlib.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xlxyvergil.xlvlib.bow.BowEngine;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CrossbowItem.class)
public abstract class CrossbowItemMixin {
    @WrapOperation(method = "releaseUsing", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/CrossbowItem;getUseDuration(Lnet/minecraft/world/item/ItemStack;)I"))
    private int xlvlib$releaseDuration(CrossbowItem self, ItemStack weapon, Operation<Integer> original,
                                       ItemStack unused, Level level, LivingEntity shooter, int remaining) {
        return BowEngine.crossbowChargeTicks(weapon, shooter) + 3;
    }

    @WrapOperation(method = "onUseTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;getUseDuration()I"))
    private int xlvlib$tickDuration(ItemStack weapon, Operation<Integer> original,
                                    Level level, LivingEntity shooter, ItemStack unused, int remaining) {
        return BowEngine.crossbowChargeTicks(weapon, shooter) + 3;
    }

    @WrapOperation(method = "releaseUsing", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/CrossbowItem;getPowerForTime(ILnet/minecraft/world/item/ItemStack;)F"))
    private float xlvlib$chargePower(int elapsed, ItemStack weapon, Operation<Float> original,
                                     ItemStack unused, Level level, LivingEntity shooter, int remaining) {
        return Math.min(1.0F, (float) elapsed / BowEngine.crossbowChargeTicks(weapon, shooter));
    }

    @WrapOperation(method = "onUseTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/CrossbowItem;getChargeDuration(Lnet/minecraft/world/item/ItemStack;)I"))
    private int xlvlib$chargeSound(ItemStack weapon, Operation<Integer> original,
                                   Level level, LivingEntity shooter, ItemStack unused, int remaining) {
        return BowEngine.crossbowChargeTicks(weapon, shooter);
    }
}
