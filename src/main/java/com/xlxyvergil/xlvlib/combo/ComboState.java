package com.xlxyvergil.xlvlib.combo;

/** Transient server-side state; never serialize or copy on death. */
public final class ComboState {
    public net.minecraft.world.item.ItemStack mainHand;
    public int mainHandSlot = -1;
    public int combat;
    public long lastHitTime = -1;
    ComboSync.Sent sent;
    public long expiresAt;
    public long durationTicks;
}
