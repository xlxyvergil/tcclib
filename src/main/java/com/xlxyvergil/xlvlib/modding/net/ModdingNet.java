package com.xlxyvergil.xlvlib.modding.net;

import com.xlxyvergil.xlvlib.workbench.menu.TeshinActionContext;

import com.xlxyvergil.xlvlib.Xlvlib;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

/** xlvlib:modding v2: catalyst, polarity, result, select, context, exchange. */
public final class ModdingNet {

    /** {@code xlvlib:modding} 的协议版本。 */
    public static final String PROTOCOL_VERSION = "2";

    /** 通道 id：{@code xlvlib:modding}。 */
    public static final ResourceLocation CHANNEL_ID = ResourceLocation.fromNamespaceAndPath(Xlvlib.MODID, "modding");

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            CHANNEL_ID,
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals);

    private static boolean initialized;

    private ModdingNet() {
    }

    /** 幂等注册六个包。 */
    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        int id = 0;
        CHANNEL.registerMessage(id++, CatalyzeC2SPacket.class,
                CatalyzeC2SPacket::encode,
                CatalyzeC2SPacket::decode,
                CatalyzeC2SPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, SetPolarityC2SPacket.class,
                SetPolarityC2SPacket::encode,
                SetPolarityC2SPacket::decode,
                SetPolarityC2SPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, ModdingResultS2CPacket.class,
                ModdingResultS2CPacket::encode,
                ModdingResultS2CPacket::decode,
                ModdingResultS2CPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, TeshinActionContext.Select.class, TeshinWire::select, TeshinWire::select,
                TeshinWire::handleSelect, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, TeshinWire.Ack.class, TeshinWire::ack, TeshinWire::ack,
                TeshinWire::handleAck, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id, TeshinActionContext.Exchange.class, TeshinWire::exchange, TeshinWire::exchange,
                TeshinWire::handleExchange, Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }
    public static void select(TeshinActionContext.Select packet) { CHANNEL.sendToServer(packet); }
    public static void exchange(TeshinActionContext.Exchange packet) { CHANNEL.sendToServer(packet); }
    public static void sendCatalyze(TeshinActionContext c) { CHANNEL.sendToServer(new CatalyzeC2SPacket(c)); }
    public static void sendSetPolarity(TeshinActionContext c, ResourceLocation group, int index, int polarityId) {
        CHANNEL.sendToServer(new SetPolarityC2SPacket(c, group, index, polarityId));
    }
    public static void sync(ServerPlayer player, TeshinWire.Ack ack) {
        CHANNEL.sendTo(ack, player.connection.connection, NetworkDirection.PLAY_TO_CLIENT);
    }
    static void sendResult(ServerPlayer player, TeshinActionContext c, int action, ModdingResultS2CPacket.Status status) {
        CHANNEL.sendTo(new ModdingResultS2CPacket(c, action, status.ordinal()),
                player.connection.connection, NetworkDirection.PLAY_TO_CLIENT);
    }
}
