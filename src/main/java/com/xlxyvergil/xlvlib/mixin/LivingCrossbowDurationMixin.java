package com.xlxyvergil.xlvlib.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xlxyvergil.xlvlib.bow.BowEngine;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public abstract class LivingCrossbowDurationMixin {
    @WrapOperation(method = {"startUsingItem", "onSyncedDataUpdated"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;getUseDuration()I"))
    private int xlvlib$useDuration(ItemStack weapon, Operation<Integer> original) {
        if (weapon.getItem() instanceof CrossbowItem)
            return BowEngine.crossbowChargeTicks(weapon, (LivingEntity) (Object) this) + 3;
        return original.call(weapon);
    }
}
