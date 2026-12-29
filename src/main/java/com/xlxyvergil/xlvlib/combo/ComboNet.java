package com.xlxyvergil.xlvlib.combo;

import com.xlxyvergil.xlvlib.Xlvlib;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

@Mod.EventBusSubscriber(modid = Xlvlib.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ComboNet {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(Xlvlib.id("combo"),
            () -> VERSION, VERSION::equals, VERSION::equals);
    private ComboNet() {}

    @SubscribeEvent
    public static void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            CHANNEL.registerMessage(0, Packet.class, Packet::encode, Packet::decode,
                    Packet::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        });
    }

    public static void send(ServerPlayer player, ComboSnapshot snapshot, String dimension) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Packet(snapshot.initial(), snapshot.combat(),
                snapshot.durationTicks(), player.level().getGameTime() + snapshot.remainingTicks(), dimension));
    }

    public record Packet(int initial, int combat, long duration, long expiry, String dimension) {
        static void encode(Packet p, FriendlyByteBuf buf) {
            buf.writeVarInt(p.initial); buf.writeVarInt(p.combat);
            buf.writeVarLong(p.duration); buf.writeVarLong(p.expiry); buf.writeUtf(p.dimension, 256);
        }
        static Packet decode(FriendlyByteBuf buf) {
            return new Packet(buf.readVarInt(), buf.readVarInt(), buf.readVarLong(), buf.readVarLong(), buf.readUtf(256));
        }
        static void handle(Packet p, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            context.enqueueWork(() -> ComboClientView.accept(p.initial, p.combat, p.duration, p.expiry, p.dimension));
            context.setPacketHandled(true);
        }
    }
}
