package com.xlxyvergil.xlvlib.combo;

import com.xlxyvergil.xlvlib.Xlvlib;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

@EventBusSubscriber(modid = Xlvlib.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class ComboNet {
    private ComboNet() {}

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(Packet.TYPE, Packet.CODEC, Packet::handle);
    }

    public static void send(ServerPlayer player, ComboSnapshot snapshot, String dimension) {
        PacketDistributor.sendToPlayer(player, new Packet(snapshot.initial(), snapshot.combat(),
                snapshot.durationTicks(), player.level().getGameTime() + snapshot.remainingTicks(), dimension));
    }

    public record Packet(int initial, int combat, long duration, long expiry, String dimension) implements CustomPacketPayload {
        public static final Type<Packet> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Xlvlib.MODID, "combo"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Packet> CODEC = new StreamCodec<>() {
            public Packet decode(RegistryFriendlyByteBuf buf) {
                return new Packet(buf.readVarInt(), buf.readVarInt(), buf.readVarLong(), buf.readVarLong(), buf.readUtf(256));
            }
            public void encode(RegistryFriendlyByteBuf buf, Packet p) {
                buf.writeVarInt(p.initial); buf.writeVarInt(p.combat);
                buf.writeVarLong(p.duration); buf.writeVarLong(p.expiry); buf.writeUtf(p.dimension, 256);
            }
        };
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
        public static void handle(Packet p, IPayloadContext context) {
            ComboClientView.accept(p.initial, p.combat, p.duration, p.expiry, p.dimension);
        }
    }
}
