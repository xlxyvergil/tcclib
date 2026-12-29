package com.xlxyvergil.xlvlib.mixin;

import net.minecraft.world.entity.projectile.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractArrow.class)
public interface ArrowPierceAccessor {
    @Invoker("setPierceLevel") void xlvlib$setPierceLevel(byte level);
}
