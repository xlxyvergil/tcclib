package com.xlxyvergil.xlvlib.combo;

import com.xlxyvergil.xlvlib.attribute.LibAttributes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Server-authoritative transient combo state. */
public final class ComboApi {
    private ComboApi() {}

    public static ComboSnapshot snapshot(Player player) {
        if (!player.isAlive()) return ComboSnapshot.EMPTY;
        if (player.level().isClientSide) return player.isLocalPlayer()
                ? ComboClientView.snapshot(player.level().dimension().location().toString(), player.level().getGameTime())
                : ComboSnapshot.EMPTY;
        if (player instanceof ServerPlayer server) {
            return server.getCapability(ComboStorage.CAPABILITY)
                    .map(state -> snapshot(server, state)).orElse(ComboSnapshot.EMPTY);
        }
        if (!com.xlxyvergil.xlvlib.util.GunTypeChecker.isHoldingMeleeWeapon(player)) return ComboSnapshot.EMPTY;
        return ComboSnapshot.of(nonnegativeInt(player.getAttributeValue(LibAttributes.INITIAL_COMBO.get())), 0, 0, 0);
    }

    public static ComboSnapshot snapshot(ServerPlayer player, ComboState state) {
        if (!player.isAlive() || !com.xlxyvergil.xlvlib.util.GunTypeChecker.isHoldingMeleeWeapon(player)) return ComboSnapshot.EMPTY;
        int initial = nonnegativeInt(player.getAttributeValue(LibAttributes.INITIAL_COMBO.get()));
        normalize(player, state);
        long remaining = state.combat == 0 ? 0 : Math.max(0, state.expiresAt - player.level().getGameTime());
        return ComboSnapshot.of(initial, state.combat, remaining, state.durationTicks);
    }

    public static void addCombo(ServerPlayer player, int amount) {
        player.getCapability(ComboStorage.CAPABILITY).ifPresent(state -> addCombo(player, state, amount));
    }

    public static void addCombo(ServerPlayer player, ComboState state, int amount) {
        normalize(player, state);
        if (amount <= 0) return;
        long duration = duration(player);
        if (duration <= 0) {
            resetState(state);
            return;
        }
        state.combat = (int) Math.min(ComboSnapshot.MAX_COUNT, (long) state.combat + amount);
        state.lastHitTime = player.level().getGameTime();
        normalize(player, state);
    }

    public static void resetCombo(ServerPlayer player) {
        player.getCapability(ComboStorage.CAPABILITY).ifPresent(ComboApi::resetState);
    }

    public static void resetState(ComboState state) {
        state.combat = 0;
        state.lastHitTime = -1;
        state.expiresAt = 0;
        state.durationTicks = 0;
    }

    public static ComboState state(ServerPlayer player) {
        return player.getCapability(ComboStorage.CAPABILITY).orElseThrow(
                () -> new IllegalStateException("Missing server player combo capability"));
    }

    private static void normalize(ServerPlayer player, ComboState state) {
        if (state.combat <= 0) return;
        long now = player.level().getGameTime();
        long duration = duration(player);
        if (state.lastHitTime < 0 || now < state.lastHitTime || now - state.lastHitTime >= duration) {
            resetState(state);
            return;
        }
        state.durationTicks = duration;
        state.expiresAt = state.lastHitTime > Long.MAX_VALUE - duration ? Long.MAX_VALUE : state.lastHitTime + duration;
    }

    private static int nonnegativeInt(double value) {
        if (Double.isNaN(value) || value <= 0) return 0;
        return (int) Math.min(Integer.MAX_VALUE, Math.floor(value));
    }

    private static long duration(ServerPlayer player) {
        double ticks = player.getAttributeValue(LibAttributes.COMBO_DURATION.get()) * 20.0;
        if (Double.isNaN(ticks) || ticks <= 0) return 0;
        return (long) Math.ceil(ticks);
    }
}
