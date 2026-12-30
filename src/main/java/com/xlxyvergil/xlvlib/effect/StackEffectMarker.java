package com.xlxyvergil.xlvlib.effect;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** Forge-only provenance of a library-created stack effect, independent of potion ID. */
public interface StackEffectMarker {
    String NBT_KEY = "xlvlib:stack_amplifier";
    int PACKET_FLAG = 0x80;

    boolean xlvlib$isStackEffect();
    void xlvlib$setStackEffect(boolean marked);

    static boolean hasValidExtension(CompoundTag tag) {
        int value = tag.getInt(NBT_KEY);
        return tag.contains(NBT_KEY, Tag.TAG_INT) && tag.contains("Amplifier", Tag.TAG_BYTE)
                && value >= 0 && value <= 255 && (byte) value == tag.getByte("Amplifier");
    }

    interface Packet {
        boolean xlvlib$isStackEffectPacket();
    }
}
