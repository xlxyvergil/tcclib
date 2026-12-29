package com.xlxyvergil.xlvlib.combo;

import net.minecraft.server.level.ServerPlayer;

/** Owner-only snapshots, sent only when authoritative data or its expiry changes. */
public final class ComboSync {
    record Sent(int initial, int combat, long duration, long expiry, String dimension) {}
    private ComboSync() {}

    public static void tick(ServerPlayer player, ComboState state, ComboSnapshot snapshot) {
        String dimension = player.level().dimension().location().toString();
        Sent next = new Sent(snapshot.initial(), snapshot.combat(), snapshot.durationTicks(),
                snapshot.combat() == 0 ? 0 : state.expiresAt, dimension);
        if (!next.equals(state.sent)) {
            ComboNet.send(player, snapshot, dimension);
            state.sent = next;
        }
    }
}
