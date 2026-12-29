package com.xlxyvergil.xlvlib.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xlxyvergil.xlvlib.bow.BowEngine;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CrossbowItem.class)
public abstract class CrossbowItemMixin {
    @WrapMethod(method = "performShooting")
    private static void xlvlib$shotScope(Level level, LivingEntity shooter, InteractionHand hand,
                                         ItemStack weapon, float velocity, float inaccuracy,
                                         Operation<Void> original) {
        if (level.isClientSide) {
            original.call(level, shooter, hand, weapon, velocity, inaccuracy);
            return;
        }
        try (BowEngine.ShotScope ignored = BowEngine.beginShot(weapon, shooter)) {
            original.call(level, shooter, hand, weapon, velocity, inaccuracy);
        }
    }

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

    @WrapOperation(method = "shootProjectile", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private static boolean xlvlib$prepareProjectile(Level level, Entity entity, Operation<Boolean> original) {
        if (!level.isClientSide) BowEngine.prepareProjectile(entity);
        boolean spawned = original.call(level, entity);
        if (spawned && !level.isClientSide) BowEngine.spawnExtras(level, entity);
        return spawned;
    }
}
