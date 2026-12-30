package com.xlxyvergil.xlvlib.effect;

import net.minecraft.nbt.CompoundTag;

/** Validate the extension without requiring a running Mixin transformer. */
public final class StackMarkerSmoke {
    public static void main(String[] args) {
        for (int amplifier = 0; amplifier <= 255; amplifier++) {
            var tag = new CompoundTag();
            tag.putByte("Amplifier", (byte) amplifier);
            if (StackEffectMarker.hasValidExtension(tag)) throw new AssertionError("unmarked");
            tag.putInt(StackEffectMarker.NBT_KEY, amplifier);
            if (!StackEffectMarker.hasValidExtension(tag)) throw new AssertionError(amplifier);
            tag.putInt(StackEffectMarker.NBT_KEY, amplifier ^ 1);
            if (StackEffectMarker.hasValidExtension(tag)) throw new AssertionError("mismatched");
            tag.putInt(StackEffectMarker.NBT_KEY, amplifier + 256);
            if (StackEffectMarker.hasValidExtension(tag)) throw new AssertionError("out of range");
        }
    }
}
