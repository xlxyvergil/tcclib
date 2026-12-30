package com.xlxyvergil.xlvlib.mixin;

import com.xlxyvergil.xlvlib.effect.StackEffectMarker;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MobEffectInstance.class)
abstract class StackEffectInstanceMixin implements StackEffectMarker {
    @Shadow private int amplifier;
    @Unique private boolean xlvlib$stackEffect;

    @Override public boolean xlvlib$isStackEffect() { return xlvlib$stackEffect; }
    @Override public void xlvlib$setStackEffect(boolean marked) { xlvlib$stackEffect = marked; }

    // Both copy construction and promotion of a hidden effect use setDetailsFrom.
    @Inject(method = "setDetailsFrom", at = @At("RETURN"))
    private void xlvlib$copyMarker(MobEffectInstance from, CallbackInfo ci) {
        xlvlib$stackEffect = ((StackEffectMarker) (Object) from).xlvlib$isStackEffect();
    }

    // Vanilla has already copied the old state into the hidden chain at this point.
    // A duration-only refresh does not replace the active amplifier or its provenance.
    @Inject(method = "update", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/world/effect/MobEffectInstance;amplifier:I"))
    private void xlvlib$replaceMarker(MobEffectInstance from, CallbackInfoReturnable<Boolean> cir) {
        xlvlib$stackEffect = ((StackEffectMarker) (Object) from).xlvlib$isStackEffect();
    }

    @Inject(method = "writeDetailsTo", at = @At("RETURN"))
    private void xlvlib$writeExtension(CompoundTag tag, CallbackInfo ci) {
        if (xlvlib$stackEffect && amplifier >= 0 && amplifier <= 255) tag.putInt(NBT_KEY, amplifier);
        else tag.remove(NBT_KEY);
    }

    @Redirect(method = "loadSpecifiedEffect", at = @At(value = "INVOKE", remap = false,
            target = "Ljava/lang/Math;max(II)I"))
    private static int xlvlib$restoreAmplifier(int left, int right, MobEffect effect, CompoundTag tag) {
        return StackEffectMarker.hasValidExtension(tag) ? tag.getInt(NBT_KEY) : Math.max(left, right);
    }

    @Inject(method = "loadSpecifiedEffect", at = @At("RETURN"))
    private static void xlvlib$restoreMarker(MobEffect effect, CompoundTag tag,
                                             CallbackInfoReturnable<MobEffectInstance> cir) {
        if (cir.getReturnValue() != null && StackEffectMarker.hasValidExtension(tag)) {
            ((StackEffectMarker) (Object) cir.getReturnValue()).xlvlib$setStackEffect(true);
        }
    }
}
