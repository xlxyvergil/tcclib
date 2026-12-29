package com.xlxyvergil.xlvlib.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xlxyvergil.xlvlib.bow.BowEngine;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ProjectileWeaponItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ProjectileWeaponItem.class)
public abstract class ProjectileWeaponMixin {
    @WrapOperation(method = "shoot", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean xlvlib$prepareProjectile(ServerLevel level, Entity entity, Operation<Boolean> original) {
        BowEngine.prepareProjectile(entity);
        boolean spawned = original.call(level, entity);
        if (spawned) BowEngine.spawnExtras(level, entity);
        return spawned;
    }
}
