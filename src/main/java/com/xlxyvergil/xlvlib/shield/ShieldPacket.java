package com.xlxyvergil.xlvlib.shield;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.client.shield.ShieldClientState;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record ShieldPacket(int entityId, String dimension, double current, double maximum, boolean depleted, boolean gate) implements CustomPacketPayload {
    public static final Type<ShieldPacket> TYPE = new Type<>(Xlvlib.id("shield_snapshot"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ShieldPacket> CODEC = new StreamCodec<>() {
        @Override public ShieldPacket decode(RegistryFriendlyByteBuf b) {
            return new ShieldPacket(b.readVarInt(), b.readUtf(256), b.readDouble(), b.readDouble(), b.readBoolean(), b.readBoolean());
        }
        @Override public void encode(RegistryFriendlyByteBuf b, ShieldPacket p) {
            b.writeVarInt(p.entityId); b.writeUtf(p.dimension, 256); b.writeDouble(p.current); b.writeDouble(p.maximum);
            b.writeBoolean(p.depleted); b.writeBoolean(p.gate);
        }
    };
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    public static void handle(ShieldPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> ClientSink.accept(packet));
    }
    private static final class ClientSink {
        static void accept(ShieldPacket p) {
            ShieldClientState.accept(p.entityId, p.dimension, p.current, p.maximum, p.depleted, p.gate);
        }
    }
}
