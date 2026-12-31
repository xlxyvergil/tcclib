package com.xlxyvergil.xlvlib.modding.net;

import com.xlxyvergil.xlvlib.workbench.menu.TeshinActionContext;
import com.xlxyvergil.xlvlib.workbench.menu.TeshinActionContext.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;

/** Bounded protocol-2 codecs. All menu access is enqueued on the corresponding logical main thread. */
public final class TeshinWire {
    private TeshinWire() {}
    public record Ack(TeshinActionContext current, TeshinActionContext reply, String shape) {}
    static ResourceLocation id(FriendlyByteBuf buf) {
        String raw = buf.readUtf(64);
        ResourceLocation result = ResourceLocation.tryParse(raw);
        if (result == null || !result.toString().equals(raw)) throw new IllegalArgumentException("invalid page id");
        return result;
    }
    static void put(TeshinActionContext c, FriendlyByteBuf buf) {
        buf.writeVarInt(c.containerId()); buf.writeLong(c.session()); buf.writeUtf(c.pageId().toString(), 64);
        buf.writeLong(c.revision()); buf.writeVarInt(c.requestId());
    }
    static TeshinActionContext read(FriendlyByteBuf buf, boolean initial) {
        var c = new TeshinActionContext(buf.readVarInt(), buf.readLong(), id(buf), buf.readLong(), buf.readVarInt());
        if (c.containerId() < 0 || c.session() <= 0 || c.revision() < 0 || c.requestId() < (initial ? 0 : 1))
            throw new IllegalArgumentException("invalid Teshin context");
        return c;
    }
    static void select(Select s, FriendlyByteBuf buf) { put(s.context(), buf); buf.writeUtf(s.target().toString(), 64); }
    static Select select(FriendlyByteBuf buf) { return new Select(read(buf, false), id(buf)); }
    static void handleSelect(Select s, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> ModdingServerHandler.select(ctx.get().getSender(), s));
        ctx.get().setPacketHandled(true);
    }
    static void ack(Ack a, FriendlyByteBuf buf) {
        put(a.current(), buf); buf.writeBoolean(a.reply() != null);
        if (a.reply() != null) put(a.reply(), buf);
        buf.writeUtf(a.shape(), 32767);
    }
    static Ack ack(FriendlyByteBuf buf) {
        return new Ack(read(buf, true), buf.readBoolean() ? read(buf, false) : null, buf.readUtf(32767));
    }
    static void handleAck(Ack a, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.xlxyvergil.xlvlib.client.modding.ModdingClientHandler.sync(a)));
        ctx.get().setPacketHandled(true);
    }
    static void exchange(Exchange x, FriendlyByteBuf buf) {
        put(x.context(), buf); buf.writeVarInt(x.stateId()); buf.writeVarInt(x.operation().ordinal());
        buf.writeVarInt(x.endpoint().ordinal()); buf.writeVarInt(x.index()); buf.writeVarInt(x.hotbar());
    }
    static Exchange exchange(FriendlyByteBuf buf) {
        var c = read(buf, false);
        int state = buf.readVarInt(), op = buf.readVarInt(), end = buf.readVarInt(), i = buf.readVarInt(), hot = buf.readVarInt();
        if (state < 0 || state > 32767 || op < 0 || op >= Operation.values().length || end < 0
                || end >= Endpoint.values().length || i < 0 || i > 63 || hot < -1 || hot > 8)
            throw new IllegalArgumentException("invalid exchange");
        return new Exchange(c, state, Operation.values()[op], Endpoint.values()[end], i, hot);
    }
    static void handleExchange(Exchange x, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> ModdingServerHandler.exchange(ctx.get().getSender(), x));
        ctx.get().setPacketHandled(true);
    }
}
