package com.xlxyvergil.xlvlib.mixin;

import com.xlxyvergil.xlvlib.effect.StackEffectMarker;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientboundUpdateMobEffectPacket.class)
abstract class StackEffectPacketMixin implements StackEffectMarker.Packet {
    @Shadow @Final @Mutable private byte flags;

    @Inject(method = "<init>(ILnet/minecraft/world/effect/MobEffectInstance;)V", at = @At("RETURN"))
    private void xlvlib$encodeMarker(int entityId, MobEffectInstance instance, CallbackInfo ci) {
        if (((StackEffectMarker) (Object) instance).xlvlib$isStackEffect()
                && instance.getAmplifier() >= 0 && instance.getAmplifier() <= 255) {
            flags |= StackEffectMarker.PACKET_FLAG;
        }
    }

    @Override public boolean xlvlib$isStackEffectPacket() {
        return (flags & StackEffectMarker.PACKET_FLAG) != 0;
    }
}
