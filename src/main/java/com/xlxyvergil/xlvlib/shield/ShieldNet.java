package com.xlxyvergil.xlvlib.shield;

import com.xlxyvergil.xlvlib.net.LibNet;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.network.PacketDistributor;

/** Player-only snapshots, with regeneration changes coalesced on the server thread. */
public final class ShieldNet {
    private record Sent(ShieldSnapshot snapshot, int tick) { }
    private static final Map<ServerPlayer, Sent> LAST = new WeakHashMap<>();
    private static final Map<ServerPlayer, ShieldSnapshot> PENDING = new WeakHashMap<>();
    private ShieldNet() { }
    private static boolean visibleChanged(ShieldSnapshot a, ShieldSnapshot b) {
        if (a.maximum() != b.maximum() || a.gateActive() != b.gateActive() || a.depleted() != b.depleted()) return true;
        if (Math.round(a.current() * 10) != Math.round(b.current() * 10)) return true;
        return a.maximum() > 0 && Math.round(a.current() * 100 / a.maximum()) != Math.round(b.current() * 100 / b.maximum());
    }
    public static void changed(LivingEntity entity, ShieldListener.Reason reason, ShieldSnapshot before, ShieldSnapshot after) {
        if (!(entity instanceof ServerPlayer player) || player.connection == null) return;
        Sent previous = LAST.get(player);
        if (reason != ShieldListener.Reason.REGEN || previous == null || after.current() >= after.maximum()) {
            send(player, after, true); return;
        }
        if (visibleChanged(previous.snapshot(), after)) PENDING.put(player, after);
    }
    private static void send(ServerPlayer player, ShieldSnapshot snapshot, boolean force) {
        if (player.connection == null || player.getServer() == null) return;
        Sent previous = LAST.get(player);
        if (!force && previous != null && !visibleChanged(previous.snapshot(), snapshot)) { PENDING.remove(player); return; }
        LibNet.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new ShieldPacket(player.getId(),
                player.level().dimension().location().toString(), snapshot.current(), snapshot.maximum(), snapshot.depleted(), snapshot.gateActive()));
        LAST.put(player, new Sent(snapshot, player.getServer().getTickCount()));
        PENDING.remove(player);
    }
    public static void initial(ServerPlayer player) { LAST.remove(player); PENDING.remove(player); send(player, ShieldApi.snapshot(player), true); }
    public static void updateCapacity(ServerPlayer player, ShieldSnapshot snapshot) {
        if (player.connection == null) return;
        Sent previous = LAST.get(player);
        if (previous == null) { send(player, snapshot, true); return; }
        if (previous.snapshot().maximum() != snapshot.maximum())
            changed(player, ShieldListener.Reason.CAPACITY, previous.snapshot(), snapshot);
    }
    public static void remove(ServerPlayer player) { LAST.remove(player); PENDING.remove(player); }
    public static void clear() { LAST.clear(); PENDING.clear(); }
    public static void tick(MinecraftServer server) {
        for (ServerPlayer player : new ArrayList<>(PENDING.keySet())) {
            if (player.getServer() != server || player.isRemoved()) { remove(player); continue; }
            Sent previous = LAST.get(player);
            if (previous == null || server.getTickCount() - previous.tick() >= 4) send(player, PENDING.get(player), false);
        }
    }
}
