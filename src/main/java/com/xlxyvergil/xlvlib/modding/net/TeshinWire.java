package com.xlxyvergil.xlvlib.modding.net;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.client.modding.ModdingClientHandler;
import com.xlxyvergil.xlvlib.workbench.menu.TeshinActionContext;
import com.xlxyvergil.xlvlib.workbench.menu.TeshinActionContext.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Bounded protocol-2 codecs. All menu access is enqueued on the corresponding logical main thread. */
public final class TeshinWire {
    private TeshinWire() {}

    /** Server → client: menu clock sync after a claim/ack. */
    public record Ack(TeshinActionContext current, TeshinActionContext reply, String shape)
            implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Ack> TYPE = new CustomPacketPayload.Type<>(
                ResourceLocation.fromNamespaceAndPath(Xlvlib.MODID, "modding_ack"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Ack> STREAM_CODEC = new StreamCodec<>() {
            @Override public Ack decode(RegistryFriendlyByteBuf buf) { return TeshinWire.ack(buf); }
            @Override public void encode(RegistryFriendlyByteBuf buf, Ack packet) { TeshinWire.ack(packet, buf); }
        };
        @Override public CustomPacketPayload.Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static ResourceLocation id(RegistryFriendlyByteBuf buf) {
        String raw = buf.readUtf(64);
        ResourceLocation result = ResourceLocation.tryParse(raw);
        if (result == null || !result.toString().equals(raw)) throw new IllegalArgumentException("invalid page id");
        return result;
    }
    public static void put(TeshinActionContext c, RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(c.containerId()); buf.writeLong(c.session()); buf.writeUtf(c.pageId().toString(), 64);
        buf.writeLong(c.revision()); buf.writeVarInt(c.requestId());
    }
    public static TeshinActionContext read(RegistryFriendlyByteBuf buf, boolean initial) {
        var c = new TeshinActionContext(buf.readVarInt(), buf.readLong(), id(buf), buf.readLong(), buf.readVarInt());
        if (c.containerId() < 0 || c.session() <= 0 || c.revision() < 0 || c.requestId() < (initial ? 0 : 1))
            throw new IllegalArgumentException("invalid Teshin context");
        return c;
    }
    public static void select(Select s, RegistryFriendlyByteBuf buf) { put(s.context(), buf); buf.writeUtf(s.target().toString(), 64); }
    public static Select select(RegistryFriendlyByteBuf buf) { return new Select(read(buf, false), id(buf)); }
    public static void ack(Ack a, RegistryFriendlyByteBuf buf) {
        put(a.current(), buf); buf.writeBoolean(a.reply() != null);
        if (a.reply() != null) put(a.reply(), buf);
        buf.writeUtf(a.shape(), 32767);
    }
    public static Ack ack(RegistryFriendlyByteBuf buf) {
        return new Ack(read(buf, true), buf.readBoolean() ? read(buf, false) : null, buf.readUtf(32767));
    }
    public static void exchange(Exchange x, RegistryFriendlyByteBuf buf) {
        put(x.context(), buf); buf.writeVarInt(x.stateId()); buf.writeVarInt(x.operation().ordinal());
        buf.writeVarInt(x.endpoint().ordinal()); buf.writeVarInt(x.index()); buf.writeVarInt(x.hotbar());
    }
    public static Exchange exchange(RegistryFriendlyByteBuf buf) {
        var c = read(buf, false);
        int state = buf.readVarInt(), op = buf.readVarInt(), end = buf.readVarInt(), i = buf.readVarInt(), hot = buf.readVarInt();
        if (state < 0 || state > 32767 || op < 0 || op >= Operation.values().length || end < 0
                || end >= Endpoint.values().length || i < 0 || i > 63 || hot < -1 || hot > 8)
            throw new IllegalArgumentException("invalid exchange");
        return new Exchange(c, state, Operation.values()[op], Endpoint.values()[end], i, hot);
    }

    /** Server handler: claim the page context and switch page. */
    public static void handleSelect(Select s, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) ModdingServerHandler.select(player, s);
        });
    }
    /** Server handler: claim the page context and apply one slot exchange. */
    public static void handleExchange(Exchange x, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) ModdingServerHandler.exchange(player, x);
        });
    }
    /** Client handler: apply the menu clock sync and notify the screen. */
    public static void handleAck(Ack a, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (FMLEnvironment.dist.isClient()) ModdingClientHandler.sync(a);
        });
    }
}
