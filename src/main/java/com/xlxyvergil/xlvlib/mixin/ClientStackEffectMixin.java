package com.xlxyvergil.xlvlib.mixin;

import com.xlxyvergil.xlvlib.effect.StackEffectMarker;
import java.util.Optional;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ClientPacketListener.class)
abstract class ClientStackEffectMixin {
    // Restore both the value and its provenance on the exact instance being installed.
    @Redirect(method = "handleUpdateMobEffect", at = @At(value = "NEW",
            target = "net/minecraft/world/effect/MobEffectInstance"))
    private MobEffectInstance xlvlib$decodeEffect(MobEffect effect, int duration, int amplifier,
            boolean ambient, boolean visible, boolean showIcon, MobEffectInstance hidden,
            Optional<MobEffectInstance.FactorData> factor, ClientboundUpdateMobEffectPacket packet) {
        boolean marked = ((StackEffectMarker.Packet) (Object) packet).xlvlib$isStackEffectPacket();
        MobEffectInstance instance = new MobEffectInstance(effect, duration, marked ? amplifier & 255 : amplifier,
                ambient, visible, showIcon, hidden, factor);
        if (marked) ((StackEffectMarker) (Object) instance).xlvlib$setStackEffect(true);
        return instance;
    }
}
