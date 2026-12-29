package com.xlxyvergil.xlvlib.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xlxyvergil.xlvlib.bow.BowEngine;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BowItem.class)
public abstract class BowItemMixin {
    @WrapOperation(method = "releaseUsing", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/BowItem;getPowerForTime(I)F"))
    private float xlvlib$drawPower(int elapsed, Operation<Float> original,
                                   ItemStack weapon, Level level, LivingEntity shooter, int remaining) {
        return original.call(BowEngine.scaledBowTicks(elapsed, weapon, shooter));
    }
}
