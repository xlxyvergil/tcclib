package com.xlxyvergil.xlvlib.shield;

import com.xlxyvergil.xlvlib.client.shield.ShieldClientState;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

public record ShieldPacket(int entityId, String dimension, double current, double maximum, boolean depleted, boolean gate) {
    public static void encode(ShieldPacket p, FriendlyByteBuf b) {
        b.writeVarInt(p.entityId); b.writeUtf(p.dimension, 256); b.writeDouble(p.current); b.writeDouble(p.maximum);
        b.writeBoolean(p.depleted); b.writeBoolean(p.gate);
    }
    public static ShieldPacket decode(FriendlyByteBuf b) {
        return new ShieldPacket(b.readVarInt(), b.readUtf(256), b.readDouble(), b.readDouble(), b.readBoolean(), b.readBoolean());
    }
    public static void handle(ShieldPacket p, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientSink.accept(p)));
        context.setPacketHandled(true);
    }
    private static final class ClientSink {
        static void accept(ShieldPacket p) {
            ShieldClientState.accept(p.entityId, p.dimension, p.current, p.maximum, p.depleted, p.gate);
        }
    }
}
